import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.FieldKey;
import com.reandroid.dex.key.MethodKey;
import com.reandroid.dex.model.DexClass;
import com.reandroid.dex.model.DexFile;
import com.reandroid.dex.model.DexInstruction;
import com.reandroid.dex.model.DexMethod;
import com.reandroid.dex.smali.SmaliReader;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Iterator;

/** Attaches the exact result category pager after the native ViewPager2 assignment. */
class PatchSearchResultCategoryOwner {
    private static final String FRAGMENT =
            "Lcom/apple/android/music/search/fragments/viewpager/Search2ResultsPagerFragment;";
    private static final String OWNER = "Ltv/applemusic/navigation/search/SearchResultCategoryOwner;";
    private static final String CREATE = "->onViewCreated(Landroid/view/View;Landroid/os/Bundle;)V";
    private static final String DESTROY = "->onDestroyView()V";

    public static void main(String[] args) throws IOException {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input-classes3.dex output.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod create = method(dex, FRAGMENT + CREATE, 11);
            DexInstruction assign = instruction(create, 0x1e);
            if (!assign.is(Opcode.IPUT_OBJECT) || !Arrays.equals(assign.getRegisters(), new int[]{3, 8})
                    || !FieldKey.parse(FRAGMENT + "->g0:Landroidx/viewpager2/widget/ViewPager2;").equals(assign.getKey())) {
                throw new IllegalStateException("Native results pager assignment changed");
            }
            DexInstruction attach = assign.createNext(Opcode.INVOKE_STATIC);
            attach.setRegisters(new int[]{8});
            attach.setKey(MethodKey.parse(OWNER + "->attach(Ljava/lang/Object;)V"));

            DexMethod destroy = method(dex, FRAGMENT + DESTROY, 5);
            String source = destroy.toSmaliString();
            String locals = "    .locals 4";
            int index = source.indexOf(locals);
            if (index < 0) throw new IllegalStateException("Native results pager locals changed");
            int end = index + locals.length();
            String updated = source.substring(0, end) + "\n    invoke-static {p0}, " + OWNER
                    + "->detach(Ljava/lang/Object;)V\n" + source.substring(end);
            DexClass type = destroy.getDexClass();
            destroy.removeSelf();
            type.parseMethod(SmaliReader.of(updated)).clearDebug();
            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static DexMethod method(DexFile dex, String key, int registers) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(key));
        if (method == null || method.getRegistersCount() != registers) {
            throw new IllegalStateException("Native method register contract changed: " + key);
        }
        return method;
    }

    private static DexInstruction instruction(DexMethod method, int pc) {
        for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext(); ) {
            DexInstruction instruction = it.next();
            if (instruction.getAddress() == pc) return instruction;
        }
        throw new IllegalStateException("Missing native result pager assignment");
    }
}
