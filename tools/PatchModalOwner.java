import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.MethodKey;
import com.reandroid.dex.model.DexFile;
import com.reandroid.dex.model.DexInstruction;
import com.reandroid.dex.model.DexMethod;

import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Iterator;

/** Connects one native ActionSheetDialogFragment variant and its real row-binding callback. */
class PatchModalOwner {
    private static final String SHEET =
            "Lcom/apple/android/music/common/actionsheet/ActionSheetDialogFragment;";
    private static final String DIALOG = "Lcom/apple/android/music/common/actionsheet/v;";
    private static final String BRIDGE = "Ltv/applemusic/navigation/modal/PinnedActionSheetOwner;";
    private static final String CREATE = "->onViewCreated(Landroid/view/View;Landroid/os/Bundle;)V";
    private static final String DESTROY = "->onDestroyView()V";
    private static final String DIALOG_CREATE = "->onCreateDialog(Landroid/os/Bundle;)Landroid/app/Dialog;";
    private static final String BIND = "LZ6/d;->y(LZ6/d$b;I)V";
    private static final String OPEN = "Lcom/apple/android/music/common/t;->r0("
            + "Landroidx/fragment/app/s;Lcom/apple/android/music/model/CollectionItemView;"
            + "Lcom/apple/android/music/model/CollectionItemView;IZZZLcom/apple/android/music/common/actionsheet/J;)V";
    private static final String ROW_BIND =
            "LZ6/d$b;->s(Lcom/apple/android/music/model/CollectionItemView;Lcom/apple/android/music/common/U0;Lq8/w0;Lf8/g;)V";

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: preceding-classes2.dex output.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod dialog = method(dex, SHEET + DIALOG_CREATE, 4);
            verify(at(dialog, 0xa), Opcode.INVOKE_DIRECT, DIALOG + "-><init>(Landroid/content/Context;I)V",
                    3, 0, 1);
            verify(at(dialog, 0xd), Opcode.INVOKE_VIRTUAL,
                    "Landroid/app/Dialog;->getWindow()Landroid/view/Window;", 3);

            DexMethod open = method(dex, OPEN, 11);
            DexInstruction show = at(open, 0x108);
            verify(show, Opcode.INVOKE_VIRTUAL,
                    "Landroidx/fragment/app/DialogFragment;->show(Landroidx/fragment/app/F;Ljava/lang/String;)V",
                    4, 2, 5);
            verify(at(open, 0x10b), Opcode.INVOKE_VIRTUAL,
                    "Landroid/app/Activity;->getCurrentFocus()Landroid/view/View;", 3);
            verify(at(open, 0x111), Opcode.INVOKE_VIRTUAL, "Landroid/view/View;->clearFocus()V", 2);
            hook(show.createPrevious(false, Opcode.INVOKE_STATIC),
                    "prepare(Ljava/lang/Object;Landroid/app/Activity;)V", 4, 3);
            open.clearDebug();

            DexMethod create = method(dex, SHEET + CREATE, 3);
            DexInstruction originalCreate = at(create, 0);
            verify(originalCreate, Opcode.INVOKE_SUPER, "Landroidx/fragment/app/n;" + CREATE, 0, 1, 2);
            if (!at(create, 0x10).is(Opcode.RETURN_VOID)) {
                throw new IllegalStateException("Original sheet lifecycle tail changed");
            }
            hook(originalCreate.createNext(Opcode.INVOKE_STATIC),
                    "attach(Ljava/lang/Object;Landroid/view/View;)V", 0, 1);
            create.clearDebug();

            DexMethod destroy = method(dex, SHEET + DESTROY, 2);
            DexInstruction originalDestroy = at(destroy, 0);
            verify(originalDestroy, Opcode.INVOKE_SUPER,
                    "Landroidx/fragment/app/DialogFragment;" + DESTROY, 1);
            hook(originalDestroy.createPrevious(false, Opcode.INVOKE_STATIC), "detach(Ljava/lang/Object;)V", 1);
            destroy.clearDebug();

            DexMethod bind = method(dex, BIND, 8);
            DexInstruction nativeBind = at(bind, 0xe9);
            verify(nativeBind, Opcode.INVOKE_VIRTUAL, ROW_BIND, 6, 1, 0, 2, 3);
            verify(at(bind, 0xec), Opcode.INVOKE_VIRTUAL,
                    "LZ6/d;->x(ILcom/apple/android/music/model/CollectionItemView;)V", 5, 7, 1);
            hook(nativeBind.createNext(Opcode.INVOKE_STATIC),
                    "modelBound(Ljava/lang/Object;Ljava/lang/Object;ILjava/lang/Object;)V", 5, 6, 7, 1);
            bind.clearDebug();

            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static DexMethod method(DexFile dex, String key, int registers) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(key));
        if (method == null || method.getRegistersCount() != registers) {
            throw new IllegalStateException("Unexpected modal contract " + key);
        }
        return method;
    }

    private static DexInstruction at(DexMethod method, int address) {
        Iterator<DexInstruction> instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction instruction = instructions.next();
            if (instruction.getAddress() == address) return instruction;
        }
        throw new IllegalStateException("Missing pinned modal opcode at " + address);
    }

    private static void verify(DexInstruction instruction, Opcode opcode, String reference, int... registers) {
        if (!instruction.is(opcode) || !MethodKey.parse(reference).equals(instruction.getKeyAsMethod())
                || !Arrays.equals(instruction.getRegisters(), registers)) {
            throw new IllegalStateException("Unexpected native modal call " + reference);
        }
    }

    private static void hook(DexInstruction instruction, String signature, int... registers) {
        instruction.setRegisters(registers);
        instruction.setKey(MethodKey.parse(BRIDGE + "->" + signature));
    }
}
