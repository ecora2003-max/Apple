import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.MethodKey;
import com.reandroid.dex.model.DexFile;
import com.reandroid.dex.model.DexInstruction;
import com.reandroid.dex.model.DexMethod;
import com.reandroid.dex.model.DexClass;
import com.reandroid.dex.smali.SmaliReader;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.zip.ZipFile;

/** Early, opt-in dispatch at the pinned app's final AppCompat key method. */
class PatchNavigationDispatch {
    private static final String DEX_SHA =
            "3af3e5cb6258d54d8aca0dd196f8bc3da47a278d6398e46d9e2666b625bd13cc";
    private static final MethodKey DISPATCH = MethodKey.parse("Lk/d;->dispatchKeyEvent(Landroid/view/KeyEvent;)Z");
    private static final MethodKey KEY_CODE = MethodKey.parse("Landroid/view/KeyEvent;->getKeyCode()I");
    private static final MethodKey BRIDGE = MethodKey.parse(
            "Ltv/applemusic/navigation/host/AndroidWindowNavigation;->dispatch(Landroid/app/Activity;Landroid/view/KeyEvent;)Z");

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input.apk output.dex");
        try (ZipFile apk = new ZipFile(args[0]); InputStream input = apk.getInputStream(apk.getEntry("classes.dex"))) {
            byte[] original = input.readAllBytes();
            if (!DEX_SHA.equals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(original)))) {
                throw new IllegalStateException("Unexpected original dispatch DEX");
            }
            try (DexFile dex = DexFile.read(original)) {
                DexMethod method = dex.getDeclaredMethod(DISPATCH);
                if (method == null || method.getRegistersCount() != 5) {
                    throw new IllegalStateException("Original dispatch register contract changed");
                }
                DexInstruction first = method.getInstructions().next();
                if (first.getAddress() != 0 || !first.is(Opcode.INVOKE_VIRTUAL)
                        || !KEY_CODE.equals(first.getKeyAsMethod()) || !Arrays.equals(first.getRegisters(), new int[]{4})) {
                    throw new IllegalStateException("Original dispatch entry changed");
                }
                String originalSmali = method.toSmaliString();
                String marker = "    .locals 3";
                int insertion = originalSmali.indexOf(marker);
                if (insertion < 0 || originalSmali.indexOf(marker, insertion + 1) >= 0
                        || originalSmali.contains(":tv_navigation_original")) {
                    throw new IllegalStateException("Unexpected original smali structure");
                }
                insertion += marker.length();
                String prefix = "\n    invoke-static {p0, p1}, " + BRIDGE
                        + "\n    move-result v0\n    if-eqz v0, :tv_navigation_original"
                        + "\n    return v0\n    :tv_navigation_original\n";
                String rewritten = originalSmali.substring(0, insertion) + prefix + originalSmali.substring(insertion);
                DexClass owner = method.getDexClass();
                method.removeSelf();
                DexMethod patched = owner.parseMethod(SmaliReader.of(rewritten));
                // The serializer cannot reconstruct the parameter debug table from this
                // method's anonymous debug locals. Drop debug metadata only on this method.
                patched.clearDebug();
                dex.refreshFull();
                try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW,
                        StandardOpenOption.WRITE)) {
                    dex.write(output);
                }
            }
        }
    }
}
