import com.reandroid.dex.ins.Opcode;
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

/** Library request, original response publication, and actual native RecyclerView lifetime. */
class PatchSearchLibraryHintOwner {
    private static final String FRAGMENT =
            "Lcom/apple/android/music/search/fragments/viewpager/Search2LibraryFragment;";
    private static final String MODEL = "Lcom/apple/android/music/search/Search2PageResultsViewModel;";
    private static final String CREATE = "->onViewCreated(Landroid/view/View;Landroid/os/Bundle;)V";
    private static final String DESTROY = "->onDestroyView()V";
    private static final String REQUEST = "->performSearch(Ljava/lang/String;LCa/a$a;)V";
    private static final String RESPONSE =
            "->notifyResults(Lcom/apple/android/music/mediaapi/repository/MediaApiSearchResultsResponse;)V";
    private static final String OWNER = "Ltv/applemusic/navigation/search/SearchLibraryHintOwner;";

    public static void main(String[] args) throws IOException {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input-classes3.dex output.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod create = method(dex, FRAGMENT + CREATE, 9);
            DexInstruction nativeAdapter = at(create, 0xe3);
            check(nativeAdapter, Opcode.INVOKE_VIRTUAL,
                    "Landroidx/recyclerview/widget/RecyclerView;->setAdapter(Landroidx/recyclerview/widget/RecyclerView$f;)V",
                    0, 8);
            add(nativeAdapter, "attach(Ljava/lang/Object;Landroid/view/View;Ljava/lang/Object;)V", 6, 0, 7);

            DexMethod request = method(dex, MODEL + REQUEST, 10);
            DexInstruction setTerm = at(request, 0x3f);
            check(setTerm, Opcode.INVOKE_VIRTUAL,
                    "Lcom/apple/android/music/search/Search2ViewModel;->setLastSearchedTerm(Ljava/lang/String;)V",
                    7, 8);
            add(setTerm, "requestStarted(Ljava/lang/Object;Ljava/lang/String;Ljava/lang/Object;)V", 7, 8, 9);

            DexMethod response = method(dex, MODEL + RESPONSE, 7);
            DexInstruction wrapper = at(response, 0x98);
            check(wrapper, Opcode.INVOKE_DIRECT,
                    "Lcom/apple/android/music/search/Search2PageResultsViewModel$d;-><init>(Lcom/apple/android/music/mediaapi/models/internals/AppSearchResultsResponse;)V",
                    3, 4);
            add(wrapper, "responsePublished(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V", 5, 6, 4);

            DexMethod destroy = method(dex, FRAGMENT + DESTROY, 4);
            String source = destroy.toSmaliString();
            String locals = "    .locals 3";
            int index = source.indexOf(locals);
            if (index < 0) throw new IllegalStateException("Unexpected Library owner destroy method");
            index += locals.length();
            String changed = source.substring(0, index) + "\n    invoke-static {p0}, " + OWNER
                    + "->detach(Ljava/lang/Object;)V\n" + source.substring(index);
            DexClass type = destroy.getDexClass();
            destroy.removeSelf();
            type.parseMethod(SmaliReader.of(changed)).clearDebug();
            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static DexMethod method(DexFile dex, String name, int registers) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(name));
        if (method == null || method.getRegistersCount() != registers) {
            throw new IllegalStateException("Original Library hint method changed: " + name);
        }
        return method;
    }

    private static DexInstruction at(DexMethod method, int address) {
        for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext(); ) {
            DexInstruction instruction = it.next();
            if (instruction.getAddress() == address) return instruction;
        }
        throw new IllegalStateException("Missing original Library instruction");
    }

    private static void check(DexInstruction instruction, Opcode opcode, String target, int... registers) {
        if (!instruction.is(opcode) || !Arrays.equals(registers, instruction.getRegisters())
                || !MethodKey.parse(target).equals(instruction.getKeyAsMethod())) {
            throw new IllegalStateException("Original Library invoke changed: " + target);
        }
    }

    private static void add(DexInstruction call, String callback, int... registers) {
        DexInstruction hook = call.createNext(Opcode.INVOKE_STATIC);
        hook.setRegisters(registers);
        hook.setKey(MethodKey.parse(OWNER + "->" + callback));
    }
}
