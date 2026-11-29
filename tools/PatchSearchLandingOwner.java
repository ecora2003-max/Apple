import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.MethodKey;
import com.reandroid.dex.model.DexFile;
import com.reandroid.dex.model.DexInstruction;
import com.reandroid.dex.model.DexMethod;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.zip.ZipFile;

/** Install the native search overview owner at the actual RecyclerView controller assignment. */
class PatchSearchLandingOwner {
    private static final String BASIS_SHA256 =
            "3db9d6910041c0feccfeef32dec84fcc94a2e424aadd63a9f813ac09ef1189df";
    private static final MethodKey OWNER = MethodKey.parse(
            "Lcom/apple/android/music/search/fragments/activityfragment/SearchLandingFragment;->onViewCreated(Landroid/view/View;Landroid/os/Bundle;)V");
    private static final MethodKey DESTROY = MethodKey.parse(
            "Lcom/apple/android/music/search/fragments/activityfragment/SearchLandingFragment;->onDestroyView()V");
    private static final MethodKey DETACH = MethodKey.parse(
            "Ltv/applemusic/navigation/search/SearchLandingOwner;->detach(Ljava/lang/Object;)V");
    private static final MethodKey SET_CONTROLLER = MethodKey.parse(
            "Lcom/airbnb/epoxy/EpoxyRecyclerView;->setController(Lcom/airbnb/epoxy/r;)V");
    private static final MethodKey ATTACH = MethodKey.parse(
            "Ltv/applemusic/navigation/search/SearchLandingOwner;->attach(Ljava/lang/Object;Landroid/view/View;Ljava/lang/Object;)V");

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input.apk output.dex");
        try (ZipFile apk = new ZipFile(args[0]); InputStream input = apk.getInputStream(apk.getEntry("classes3.dex"))) {
            byte[] original = input.readAllBytes();
            if (!BASIS_SHA256.equals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(original)))) {
                throw new IllegalStateException("Expected exactly the pinned Atmos search owner DEX");
            }
            try (DexFile dex = DexFile.read(original)) {
                DexMethod method = dex.getDeclaredMethod(OWNER);
                if (method == null || method.getRegistersCount() != 8) {
                    throw new IllegalStateException("SearchLanding owner register contract changed");
                }
                Iterator<DexInstruction> calls = method.getInstructionsIfMethodKey(SET_CONTROLLER::equals);
                if (!calls.hasNext()) throw new IllegalStateException("Missing native controller assignment");
                DexInstruction call = calls.next();
                if (calls.hasNext() || call.getAddress() != 0x46 || !call.is(Opcode.INVOKE_VIRTUAL)
                        || !Arrays.equals(call.getRegisters(), new int[]{6, 7})) {
                    throw new IllegalStateException("SearchLanding controller assignment changed");
                }
                // v5 is this, v6 the actual RecyclerView, v7 the actual Epoxy controller.
                // Original paths skipping setController must also skip the owner hook.
                DexInstruction oldSuccessor = null;
                DexInstruction branchOne = null, branchTwo = null;
                Iterator<DexInstruction> instructions = method.getInstructions();
                while (instructions.hasNext()) {
                    DexInstruction instruction = instructions.next();
                    switch (instruction.getAddress()) {
                        case 0x49: oldSuccessor = instruction; break;
                        case 0x3c: branchOne = instruction; break;
                        case 0x40: branchTwo = instruction; break;
                        default: break;
                    }
                }
                if (oldSuccessor == null || branchOne == null || branchTwo == null
                        || branchOne.getTargetAddress() != 0x49 || branchTwo.getTargetAddress() != 0x49) {
                    throw new IllegalStateException("Unexpected conditional skip contract");
                }
                DexInstruction attach = call.createNext(Opcode.INVOKE_STATIC);
                attach.setRegisters(new int[]{5, 6, 7});
                attach.setKey(ATTACH);
                branchOne.setTargetInstruction(oldSuccessor);
                branchTwo.setTargetInstruction(oldSuccessor);
                DexMethod destroy = dex.getDeclaredMethod(DESTROY);
                if (destroy == null || destroy.getRegistersCount() != 4) {
                    throw new IllegalStateException("SearchLanding destroy register contract changed");
                }
                // Explicit owner teardown before the original lifecycle body.
                String destroySmali = destroy.toSmaliString();
                String marker = "    .locals 3";
                int insertion = destroySmali.indexOf(marker);
                if (insertion < 0 || destroySmali.indexOf(marker, insertion + 1) >= 0) {
                    throw new IllegalStateException("Unexpected destroy smali structure");
                }
                insertion += marker.length();
                String rewritten = destroySmali.substring(0, insertion)
                        + "\n    invoke-static {p0}, " + DETACH + "\n"
                        + destroySmali.substring(insertion);
                com.reandroid.dex.model.DexClass owner = destroy.getDexClass();
                destroy.removeSelf();
                owner.parseMethod(com.reandroid.dex.smali.SmaliReader.of(rewritten)).clearDebug();
                dex.refreshFull();
                Iterator<DexInstruction> inserted = dex.getDeclaredMethod(OWNER).getInstructionsIfMethodKey(ATTACH::equals);
                if (!inserted.hasNext()) throw new IllegalStateException("Missing serialized search owner call");
                DexInstruction check = inserted.next();
                if (inserted.hasNext() || check.getAddress() != 0x49
                        || !Arrays.equals(check.getRegisters(), new int[]{5, 6, 7})) {
                    throw new IllegalStateException("Unexpected search owner call insertion");
                }
                try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW,
                        StandardOpenOption.WRITE)) {
                    dex.write(output);
                }
            }
        }
    }
}
