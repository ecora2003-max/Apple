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

class PatchSearchResultBodyOwner {
    private static final String PAGE =
            "Lcom/apple/android/music/search/fragments/viewpager/Search2ResultsPageFragment;";
    private static final String QUERY = "Lcom/apple/android/music/search/SearchViewModel;";
    private static final String OWNER = "Ltv/applemusic/navigation/search/SearchResultBodyOwner;";
    private static final String CREATE = "->onViewCreated(Landroid/view/View;Landroid/os/Bundle;)V";
    private static final String DESTROY = "->onDestroyView()V";
    private static final String SET_TERM = "->setNewSearchTerm(Ljava/lang/String;)V";

    public static void main(String[] args) throws IOException {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input-classes3.dex output.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod create = method(dex, PAGE + CREATE, 8);
            DexInstruction assignment = at(create, 0xbb);
            MethodKey nativeAdapter = MethodKey.parse(
                    "Landroidx/recyclerview/widget/RecyclerView;->setAdapter(Landroidx/recyclerview/widget/RecyclerView$f;)V");
            if (!assignment.is(Opcode.INVOKE_VIRTUAL)
                    || !Arrays.equals(assignment.getRegisters(), new int[]{7, 6})
                    || !nativeAdapter.equals(assignment.getKeyAsMethod())) {
                throw new IllegalStateException("Original result RecyclerView adapter assignment changed");
            }
            DexInstruction attach = assignment.createNext(Opcode.INVOKE_STATIC);
            attach.setRegisters(new int[]{5, 7});
            attach.setKey(MethodKey.parse(OWNER + "->attach(Ljava/lang/Object;Landroid/view/View;)V"));

            DexMethod destroy = method(dex, PAGE + DESTROY, 2);
            String original = destroy.toSmaliString();
            String locals = "    .locals 1";
            int index = original.indexOf(locals);
            if (index < 0) throw new IllegalStateException("Original destruction path changed");
            int end = index + locals.length();
            rewrite(destroy, original.substring(0, end) + "\n    invoke-static {p0}, "
                    + OWNER + "->detach(Ljava/lang/Object;)V\n" + original.substring(end));

            DexMethod query = method(dex, QUERY + SET_TERM, 2);
            DexInstruction store = at(query, 0);
            if (!store.is(Opcode.IPUT_OBJECT) || !Arrays.equals(store.getRegisters(), new int[]{1, 0})
                    || !FieldKey.parse(QUERY + "->newSearchTerm:Ljava/lang/String;").equals(store.getKey())
                    || !at(query, 2).is(Opcode.RETURN_VOID)) {
                throw new IllegalStateException("Original submitted query assignment changed");
            }
            original = query.toSmaliString();
            String ret = "    return-void";
            index = original.indexOf(ret);
            if (index < 0 || original.indexOf(ret, index + 1) >= 0) {
                throw new IllegalStateException("Unexpected return from submitted query setter");
            }
            rewrite(query, original.substring(0, index) + "    invoke-static {p0, p1}, "
                    + OWNER + "->queryCommitted(Ljava/lang/Object;Ljava/lang/String;)V\n"
                    + original.substring(index));
            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static DexMethod method(DexFile dex, String target, int registers) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(target));
        if (method == null || method.getRegistersCount() != registers) {
            throw new IllegalStateException("Original result owner method changed: " + target);
        }
        return method;
    }

    private static DexInstruction at(DexMethod method, int pc) {
        for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext(); ) {
            DexInstruction instruction = it.next();
            if (instruction.getAddress() == pc) return instruction;
        }
        throw new IllegalStateException("Missing result body instruction " + pc);
    }

    private static void rewrite(DexMethod target, String changed) throws IOException {
        DexClass type = target.getDexClass();
        target.removeSelf();
        type.parseMethod(SmaliReader.of(changed)).clearDebug();
    }
}
