import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.FieldKey;
import com.reandroid.dex.key.MethodKey;
import com.reandroid.dex.model.DexClass;
import com.reandroid.dex.model.DexFile;
import com.reandroid.dex.model.DexInstruction;
import com.reandroid.dex.model.DexMethod;
import com.reandroid.dex.smali.SmaliReader;

import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Iterator;

/** Bind only the real modal lifecycle and defer its unfilled TV keyboard opening. */
class PatchGiftCardDialogOwner {
    private static final String FRAGMENT = "Lcom/apple/android/music/settings/fragment/GiftCardRedeemDialog;";
    private static final String OWNER = "Ltv/applemusic/navigation/settings/GiftCardDialogOwner;";
    private static final MethodKey ATTACH = MethodKey.parse(OWNER + "->attach(Ljava/lang/Object;Landroid/view/View;)Z");
    private static final MethodKey DETACH = MethodKey.parse(OWNER + "->detach(Ljava/lang/Object;)V");
    private static final FieldKey ROOT = FieldKey.parse("Landroidx/databinding/ViewDataBinding;->d:Landroid/view/View;");

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input3.dex output3.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod create = method(dex,
                    "onCreateView(Landroid/view/LayoutInflater;Landroid/view/ViewGroup;Landroid/os/Bundle;)Landroid/view/View;",
                    6, ATTACH);
            check(at(create, 0xa9), Opcode.INVOKE_VIRTUAL,
                    MethodKey.parse("Landroid/view/View;->callOnClick()Z"), 2);
            check(at(create, 0xb1), Opcode.INVOKE_VIRTUAL,
                    MethodKey.parse("Landroid/view/View;->requestFocus()Z"), 4);
            check(at(create, 0xc6), Opcode.INVOKE_VIRTUAL,
                    MethodKey.parse("Landroid/view/inputmethod/InputMethodManager;->toggleSoftInput(II)V"), 2,4,5);
            DexInstruction activity = at(create, 0xb4);
            check(activity, Opcode.INVOKE_VIRTUAL,
                    MethodKey.parse("Landroidx/fragment/app/n;->requireActivity()Landroidx/fragment/app/s;"), 2);
            DexInstruction afterKeyboard = at(create, 0xc9);
            check(afterKeyboard, Opcode.IGET_OBJECT, ROOT, 2,3);
            String original = create.toSmaliString();
            String anchor = "    :cond_b4\n    invoke-virtual {p0}, " + activity.getKey();
            int at = original.indexOf(anchor);
            if (at < 0 || original.indexOf(anchor, at + 1) >= 0 || !original.contains("    :cond_c9\n")) {
                throw new IllegalStateException("Original GiftCard keyboard labels changed");
            }
            // Insert before the original null-editor branch target, preserving its
            // direct path to requireActivity. Only the real focused editor can opt in.
            String hook = "    iget-object v1, p1, " + ROOT + "\n"
                    + "    invoke-static {p0, v1}, " + ATTACH + "\n"
                    + "    move-result v1\n    if-nez v1, :cond_c9\n\n";
            DexClass owner = create.getDexClass();
            create.removeSelf();
            DexMethod patched = owner.parseMethod(SmaliReader.of(original.substring(0, at) + hook + original.substring(at)));
            patched.clearDebug();

            DexMethod ready = method(dex, "onViewCreated(Landroid/view/View;Landroid/os/Bundle;)V", 5, ATTACH);
            DexInstruction observe = at(ready, 8);
            check(observe, Opcode.INVOKE_VIRTUAL,
                    MethodKey.parse(FRAGMENT + "->d1()Lcom/apple/android/music/amplify/AmplifyLoadingViewModel;"), 2);
            before(observe, ATTACH, 2, 3);
            DexMethod dismiss = method(dex, "onDismiss(Landroid/content/DialogInterface;)V", 4, DETACH);
            DexInstruction done = at(dismiss, 0x16);
            check(at(dismiss, 0x13), Opcode.INVOKE_SUPER, MethodKey.parse(
                    "Landroidx/fragment/app/DialogFragment;->onDismiss(Landroid/content/DialogInterface;)V"), 2,3);
            if (!done.is(Opcode.RETURN_VOID)) throw new IllegalStateException("Original GiftCard dismissal changed");
            before(done, DETACH, 2);

            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static DexMethod method(DexFile dex, String signature, int registers, MethodKey hook) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(FRAGMENT + "->" + signature));
        if (method == null || method.getRegistersCount() != registers
                || method.getInstructionsIfMethodKey(hook::equals).hasNext()) {
            throw new IllegalStateException("Unexpected GiftCard lifecycle " + signature);
        }
        return method;
    }

    private static DexInstruction at(DexMethod method, int address) {
        for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext();) {
            DexInstruction instruction = it.next();
            if (instruction.getAddress() == address) return instruction;
        }
        throw new IllegalStateException("Missing GiftCard lifecycle anchor");
    }

    private static void check(DexInstruction instruction, Opcode opcode, Object key, int... registers) {
        if (!instruction.is(opcode) || !Arrays.equals(instruction.getRegisters(), registers)
                || key != null && !key.equals(instruction.getKey())) {
            throw new IllegalStateException("Original GiftCard lifecycle shifted at " + instruction.getAddress());
        }
    }

    private static void before(DexInstruction anchor, MethodKey target, int... registers) {
        DexInstruction addition = anchor.createPrevious(false, Opcode.INVOKE_STATIC);
        addition.setKey(target);
        addition.setRegisters(registers);
    }
}
