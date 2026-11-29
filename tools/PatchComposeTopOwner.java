import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.FieldKey;
import com.reandroid.dex.key.MethodKey;
import com.reandroid.dex.key.TypeKey;
import com.reandroid.dex.model.DexFile;
import com.reandroid.dex.model.DexInstruction;
import com.reandroid.dex.model.DexMethod;

import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Iterator;

/** Pinned native shared top-Compose owner hooks; inputs are the existing dispatch and refresh DEX outputs. */
class PatchComposeTopOwner {
    private static final String DISPATCH_SHA = "f0cb686a42984083475f243aea1693e76b19fae5102aa440173396b83c207b1b";
    private static final String REFRESH_SHA = "a04cceab189f20021c048577c45cc700a78a1844cf5e33568b30a6c427e54f18";
    private static final String SIDE_SHA = "6b3272f5dff95a2c31ba4e453cf82f689adfea2af14ca0af11e9131bd4c6fa30";
    private static final String BRIDGE = "Ltv/applemusic/navigation/compose/PinnedTopComposeOwner;";
    private static final String FRAGMENT = "Lcom/apple/android/music/common/fragment/MusicContentFragment;";
    private static final MethodKey TAG_MENU = MethodKey.parse(BRIDGE + "->tagMenu(Ljava/lang/Object;Ljava/lang/Object;)V");
    private static final MethodKey TAG_TAB = MethodKey.parse(BRIDGE + "->tagTab(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V");
    private static final MethodKey MODEL = MethodKey.parse(BRIDGE + "->model(Ljava/lang/Object;Ljava/lang/Object;)V");
    private static final MethodKey DECORATE = MethodKey.parse(BRIDGE + "->decorate(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Z)Ljava/lang/Object;");
    private static final MethodKey MENU = MethodKey.parse(FRAGMENT + "->f1(Lz0/m;I)V");
    private static final MethodKey TAB = MethodKey.parse(FRAGMENT + "->g1(Lcom/apple/android/music/common/A;JLpi/l;Lz0/m;I)V");
    private static final MethodKey ROW = MethodKey.parse("Lcom/apple/android/music/common/fragment/j;->invoke(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;");
    private static final MethodKey ICON = MethodKey.parse("Lw0/Q1;->c(LO0/i;Lpi/a;ZLV0/g0;Lw0/K1;LH0/h;Lz0/m;I)V");
    private static final MethodKey BUTTON = MethodKey.parse("Lw0/k5;->c(Lpi/a;LO0/i;ZLV0/g0;JJFLK/K;LQ/k;LH0/h;Lz0/m;II)V");
    private static final String INVOKE2 = "->invoke(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;";
    private static final String INVOKE3 = "->invoke(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;";
    private static final String SIDE_BUTTON = "LAa/C;->f(LO0/i;LS/I0;Ljava/lang/String;Lb1/d;LV0/z;Lpi/a;Lz0/m;II)V";
    private static final String SIDE_OVERFLOW = "LAa/C;->g(LO0/i;LS/I0;Lpi/a;Lz0/m;I)V";
    private static final MethodKey LIBRARY = MethodKey.parse("Lcom/apple/android/music/library3/LibraryComposeContentFragment;->v1(Ljava/util/List;Lz0/m;I)V");
    private static final MethodKey DESTROY = MethodKey.parse(FRAGMENT + "->onDestroyView()V");
    private static final MethodKey SELECTED = bridge("selected", "OO", "V");
    private static final MethodKey ON_DESTROY = bridge("destroy", "O", "V");
    private static final MethodKey LIBRARY_PLAYLIST = bridge("libraryPlaylist", "OO", "V");
    private static final MethodKey LIBRARY_MENU = bridge("libraryMenu", "OO", "V");
    private static final MethodKey NATIVE_SHELL = bridge("sharedShell", "OOO", "V");
    private static final MethodKey CHILD_SHELL = bridge("childShell", "OO", "V");
    private static final MethodKey LEADING = bridge("leading", "OO", "V");
    private static final MethodKey TRAILING = bridge("trailing", "OOI", "V");
    private static final MethodKey SHARED_MORE = bridge("sharedMore", "OO", "V");
    private static final MethodKey SHARED_OVERFLOW = bridge("sharedOverflow", "OOO", "V");
    private static final MethodKey LIBRARY_OVERFLOW = bridge("libraryOverflow", "OOO", "V");
    private static final MethodKey ROW_DRAW = bridge("drawRow", "OOOO", "Ljava/lang/Object;");
    private static final MethodKey SELECTED_COLOR = bridge("selectedColor", "JO", "J");
    private static final MethodKey SEARCH_ICON = MethodKey.parse(FRAGMENT.substring(0, FRAGMENT.length() - 1) + "$a;" + INVOKE2);
    private static final MethodKey TAB_TEXT = MethodKey.parse(FRAGMENT.substring(0, FRAGMENT.length() - 1) + "$b;" + INVOKE3);
    private static final MethodKey PLACE_SIDE = bridge("placeSide", "OOO", "Ljava/lang/Object;");
    private static final MethodKey DECORATE_SIDE = bridge("decorateSide", "OOO", "Ljava/lang/Object;");
    private static final MethodKey SHELL = MethodKey.parse("LAa/C$a;" + INVOKE2);
    private static final MethodKey LEFT = MethodKey.parse("LAa/w;" + INVOKE2);
    private static final MethodKey RIGHT = MethodKey.parse("LAa/y;" + INVOKE3);
    private static final MethodKey NARROW = MethodKey.parse("LAa/B;" + INVOKE3);
    private static final MethodKey SIDE_RENDER = MethodKey.parse("LAa/C;->e(LO0/i;LS/I0;Lpi/a;LV0/z;LH0/h;Lz0/m;II)V");
    private static final MethodKey LIBRARY_OVERFLOW_RENDER = MethodKey.parse("LAa/C;->o(LO0/i;LS/I0;Ljava/util/List;Lz0/m;II)V");
    private static final TypeKey MODIFIER = TypeKey.parse("LO0/i;");

    public static void main(String[] args) throws Exception {
        if (args.length != 4 && args.length != 6) {
            throw new IllegalArgumentException("Usage: dispatch.dex refresh.dex output1.dex output2.dex [search.dex output3.dex]");
        }
        try (DexFile first = readPinned(Path.of(args[0]), DISPATCH_SHA);
             DexFile second = readPinned(Path.of(args[1]), REFRESH_SHA)) {
            // k5.c: prepares the real button lambda with its modifier v4, original action v12,
            // composer v0 and enabled v11. Its lambda then attaches original LK/S clickable.
            DexMethod button = method(first, BUTTON, 30);
            DexInstruction ctor = at(button, 0x6a);
            check(ctor, Opcode.INVOKE_DIRECT_RANGE,
                    "Lw0/l5;-><init>(LO0/i;LV0/g0;JFLK/K;LQ/k;ZLpi/a;FLH0/h;)V",
                    new int[]{3,4,5,6,7,8,9,10,11,12,13,14});
            decorateBefore(ctor, new int[]{4,12,0,11}, 4);
            // Q1.c: existing icon modifier before the original LK/S clickable and layout.
            DexMethod icon = method(first, ICON, 25);
            DexInstruction background = at(icon, 0xd3);
            check(background, Opcode.INVOKE_STATIC, "LK/v;->b(LO0/i;JLV0/g0;)LO0/i;",
                    new int[]{4,5,6,0});
            DexInstruction result = at(icon, 0xd6);
            if (!result.is(Opcode.MOVE_RESULT_OBJECT) || !Arrays.equals(result.getRegisters(), new int[]{4}))
                throw new IllegalStateException("Icon native modifier result changed");
            decorateBefore(at(icon, 0xd7), new int[]{4,7,13,3}, 4);

            DexMethod menu = method(second, MENU, 13);
            DexInstruction menuCall = at(menu, 0x4f);
            check(menuCall, Opcode.INVOKE_STATIC_RANGE,
                    "Lw0/Q1;->b(Lpi/a;LO0/i;ZLw0/K1;LV0/g0;LH0/h;Lz0/m;II)V",
                    new int[]{1,2,3,4,5,6,7,8,9});
            before(menuCall, TAG_MENU, new int[]{10,1});
            DexMethod tab = method(second, TAB, 23);
            DexInstruction text = at(tab, 0x117);
            check(text, Opcode.INVOKE_STATIC_RANGE,
                    "LRb/i1;->a(ZJLpi/a;LO0/i$a;ZLS/K0;LH0/h;Lz0/m;I)V",
                    new int[]{6,7,8,9,10,11,12,13,14,15});
            before(text, TAG_TAB, new int[]{1,2,9});
            DexInstruction search = at(tab, 0xb4);
            check(search, Opcode.INVOKE_STATIC_RANGE,
                    "LRb/g1;->a(ZJLpi/a;LO0/i$a;ZLH0/h;Lz0/m;I)V",
                    new int[]{6,7,8,9,10,11,12,13,14});
            before(search, TAG_TAB, new int[]{1,2,9});
            DexInstruction getSelected = at(tab, 0x5b);
            check(getSelected, Opcode.INVOKE_VIRTUAL,
                    "Lcom/apple/android/music/common/NavTabsViewModel;->getSelectedTab()Lcom/apple/android/music/common/B;",
                    new int[]{10});
            insertAfterResult(getSelected, 10, SELECTED, new int[]{1, 10});
            DexMethod row = method(second, ROW, 21);
            DexInstruction cast = at(row, 0x176);
            if (!cast.is(Opcode.CHECK_CAST) || !Arrays.equals(cast.getRegisters(), new int[]{0})
                    || !TypeKey.parse("Ljava/util/List;").equals(cast.getKey()))
                throw new IllegalStateException("Native top model cast changed");
            DexInstruction snapshot = cast.createNext(Opcode.INVOKE_STATIC);
            snapshot.setRegisters(new int[]{6,0});
            snapshot.setKey(MODEL);
            checkBefore(method(second, DESTROY, 10), 0, Opcode.INVOKE_SUPER,
                    "Lcom/apple/android/music/common/fragment/a;->onDestroyView()V",
                    new int[]{9}, ON_DESTROY, new int[]{9});
            DexMethod library = method(second, LIBRARY, 31);
            check(at(library, 0x412), Opcode.INVOKE_STATIC,
                    "Ltv/applemusic/navigation/library/LibraryRefreshAction;->append(Ljava/lang/Object;Ljava/util/List;)Ljava/util/List;",
                    new int[]{0,7});
            checkBefore(library, 0x416, Opcode.INVOKE_VIRTUAL_RANGE,
                    LIBRARY_OVERFLOW_RENDER.toString(), new int[]{4,5,6,7,8,9,10},
                    LIBRARY_MENU, new int[]{0,7});
            checkBefore(library, 0x2ae, Opcode.INVOKE_VIRTUAL_RANGE, SIDE_BUTTON,
                    new int[]{4,5,6,7,8,9,10,11,12,13}, LIBRARY_PLAYLIST, new int[]{0,10});
            DexInstruction rowModifier = at(row, 0xf0);
            check(rowModifier, Opcode.INVOKE_STATIC, "LO0/h;->c(LO0/i;Lz0/m;)LO0/i;", new int[]{1,7});
            decorateBefore(rowModifier, ROW_DRAW, new int[]{1,6,3,7}, 1);
            selectedColor(second, SEARCH_ICON, 25, 0x13b, 2, 5);
            selectedColor(second, TAB_TEXT, 31, 0x8d, 3, 2);
            first.refreshFull();
            second.refreshFull();
            verifyCount(first, ICON, DECORATE, 1);
            verifyCount(first, BUTTON, DECORATE, 1);
            verifyCount(second, MENU, TAG_MENU, 1);
            verifyCount(second, TAB, TAG_TAB, 2);
            verifyCount(second, ROW, MODEL, 1);
            verifyCount(second, TAB, SELECTED, 1);
            verifyCount(second, DESTROY, ON_DESTROY, 1);
            verifyCount(second, LIBRARY, LIBRARY_PLAYLIST, 1);
            verifyCount(second, LIBRARY, LIBRARY_MENU, 1);
            verifyCount(second, ROW, ROW_DRAW, 1);
            verifyCount(second, SEARCH_ICON, SELECTED_COLOR, 1);
            verifyCount(second, TAB_TEXT, SELECTED_COLOR, 1);
            write(first, Path.of(args[2]));
            write(second, Path.of(args[3]));
        }
        if (args.length == 6) {
            try (DexFile side = readPinned(Path.of(args[4]), SIDE_SHA)) {
                patchSide(side);
                side.refreshFull();
                write(side, Path.of(args[5]));
            }
        }
    }

    private static MethodKey bridge(String name, String arguments, String result) {
        return MethodKey.parse(BRIDGE + "->" + name + "("
                + arguments.replace("O", "Ljava/lang/Object;") + ")" + result);
    }

    private static void patchSide(DexFile side) {
        DexMethod shell = method(side, SHELL, 13);
        checkBefore(shell, 0xb9, Opcode.CONST, null, new int[]{10}, NATIVE_SHELL, new int[]{1,4,7});
        checkBefore(shell, 0x93, Opcode.NEW_INSTANCE, "LH0/h;", new int[]{12}, CHILD_SHELL, new int[]{10,11});
        checkBefore(shell, 0x84, Opcode.NEW_INSTANCE, "LH0/h;", new int[]{11}, CHILD_SHELL, new int[]{10,0});
        DexInstruction coords = at(shell, 0x39);
        check(coords, Opcode.INVOKE_VIRTUAL,
                "Lcom/apple/android/music/common/NavTabsViewModel;->getTopNavTabsCoordinates()Lm1/A;", new int[]{11});
        insertAfterResult(coords, 4, NATIVE_SHELL, new int[]{10,4,7});
        checkBefore(method(side, LEFT, 10), 0x4c, Opcode.INVOKE_VIRTUAL_RANGE,
                "LAa/C;->c(LO0/i;LS/I0;Lb1/d;Lpi/a;Lz0/m;I)V",
                new int[]{0,1,2,3,4,5,6}, LEADING, new int[]{7,4});
        DexMethod right = method(side, RIGHT, 15);
        checkBefore(right, 0x118, Opcode.INVOKE_VIRTUAL_RANGE, SIDE_OVERFLOW,
                new int[]{0,1,2,3,4,5}, SHARED_MORE, new int[]{11,3});
        checkBefore(right, 0xd4, Opcode.INVOKE_VIRTUAL_RANGE, SIDE_BUTTON,
                new int[]{0,1,2,3,4,5,6,7,8,9}, TRAILING, new int[]{11,6,10});
        checkBefore(method(side, NARROW, 23), 0xe3, Opcode.INVOKE_VIRTUAL_RANGE, SIDE_OVERFLOW,
                new int[]{3,4,5,6,7,8}, SHARED_OVERFLOW, new int[]{0,6,10});
        checkBefore(method(side, LIBRARY_OVERFLOW_RENDER, 23), 0xf6, Opcode.INVOKE_VIRTUAL_RANGE,
                SIDE_OVERFLOW, new int[]{1,2,3,4,5,6}, LIBRARY_OVERFLOW, new int[]{8,4,9});
        DexMethod sideRenderer = method(side, SIDE_RENDER, 40);
        DexInstruction sideTap = at(sideRenderer, 0x269);
        check(sideTap, Opcode.INVOKE_STATIC_RANGE, "LK/S;->b(LO0/i;LQ/k;LK/F0;ZLw1/l;Lpi/a;I)LO0/i;",
                new int[]{4,5,6,7,8,9,10});
        decorateBefore(sideTap, DECORATE_SIDE, new int[]{4,9,13}, 4);
        DexInstruction background = at(sideRenderer, 0x207);
        if (!background.is(Opcode.CONST) || !Arrays.equals(background.getRegisters(), new int[]{5})) {
            throw new IllegalStateException("Native side bubble layout prefix changed");
        }
        decorateBefore(background, PLACE_SIDE, new int[]{4,9,13}, 4);
    }

    private static void selectedColor(DexFile dex, MethodKey key, int registers, int address,
            int colorRegister, int composerRegister) {
        DexInstruction field = at(method(dex, key, registers), address);
        if (!field.is(Opcode.IGET_WIDE) || !FieldKey.parse("Lac/a;->z:J").equals(field.getKey())
                || !Arrays.equals(field.getRegisters(), new int[]{colorRegister, colorRegister == 2 ? 2 : 0})) {
            throw new IllegalStateException("Native tab selected color changed");
        }
        DexInstruction call = field.createNext(Opcode.INVOKE_STATIC);
        call.setRegisters(new int[]{colorRegister, colorRegister + 1, composerRegister});
        call.setKey(SELECTED_COLOR);
        DexInstruction result = call.createNext(Opcode.MOVE_RESULT_WIDE);
        result.setRegister(colorRegister);
    }

    private static void checkBefore(DexMethod method, int address, Opcode opcode, String target,
            int[] registers, MethodKey hook, int[] hookRegisters) {
        DexInstruction anchor = at(method, address);
        if (opcode == Opcode.INVOKE_SUPER || opcode == Opcode.INVOKE_VIRTUAL_RANGE) {
            check(anchor, opcode, target, registers);
        } else if (!anchor.is(opcode) || !Arrays.equals(anchor.getRegisters(), registers)
                || target != null && !TypeKey.parse(target).equals(anchor.getKey())) {
            throw new IllegalStateException("Native Compose hook anchor changed: " + address);
        }
        before(anchor, hook, hookRegisters);
    }

    private static void insertAfterResult(DexInstruction call, int resultRegister, MethodKey hook, int[] registers) {
        DexInstruction result = call.getNext();
        if (!result.is(Opcode.MOVE_RESULT_OBJECT) || !Arrays.equals(result.getRegisters(), new int[]{resultRegister})) {
            throw new IllegalStateException("Native Compose model result changed");
        }
        DexInstruction instruction = result.createNext(Opcode.INVOKE_STATIC);
        instruction.setRegisters(registers);
        instruction.setKey(hook);
    }

    private static DexFile readPinned(Path path, String sha) throws Exception {
        byte[] bytes = Files.readAllBytes(path);
        if (!sha.equals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes))))
            throw new IllegalStateException("Unpinned Compose input " + path.getFileName());
        return DexFile.read(bytes);
    }

    private static DexMethod method(DexFile dex, MethodKey key, int registers) {
        DexMethod method = dex.getDeclaredMethod(key);
        if (method == null || method.getRegistersCount() != registers)
            throw new IllegalStateException("Native method register contract changed: " + key);
        return method;
    }

    private static DexInstruction at(DexMethod method, int address) {
        Iterator<DexInstruction> instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction instruction = instructions.next();
            if (instruction.getAddress() == address) return instruction;
        }
        throw new IllegalStateException("Missing pinned address: " + address);
    }

    private static void check(DexInstruction call, Opcode opcode, String target, int[] registers) {
        if (!call.is(opcode) || !MethodKey.parse(target).equals(call.getKeyAsMethod())
                || !Arrays.equals(call.getRegisters(), registers))
            throw new IllegalStateException("Pinned native call changed: " + target);
    }

    private static DexInstruction before(DexInstruction anchor, MethodKey target, int[] registers) {
        DexInstruction hook = anchor.createPrevious(false, Opcode.INVOKE_STATIC);
        hook.setRegisters(registers);
        hook.setKey(target);
        return hook;
    }

    private static void decorateBefore(DexInstruction anchor, int[] registers, int resultRegister) {
        decorateBefore(anchor, DECORATE, registers, resultRegister);
    }

    private static void decorateBefore(DexInstruction anchor, MethodKey callback, int[] registers, int resultRegister) {
        DexInstruction hook = before(anchor, callback, registers);
        DexInstruction result = hook.createNext(Opcode.MOVE_RESULT_OBJECT);
        result.setRegister(resultRegister);
        DexInstruction cast = result.createNext(Opcode.CHECK_CAST);
        cast.setRegister(resultRegister);
        cast.setKey(MODIFIER);
    }

    private static void verifyCount(DexFile dex, MethodKey owner, MethodKey hook, int expected) {
        Iterator<DexInstruction> iterator = dex.getDeclaredMethod(owner).getInstructionsIfMethodKey(hook::equals);
        int count = 0;
        while (iterator.hasNext()) { iterator.next(); count++; }
        if (count != expected) throw new IllegalStateException("Unexpected Compose hook count");
    }

    private static void write(DexFile dex, Path path) throws Exception {
        try (OutputStream target = Files.newOutputStream(path, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            dex.write(target);
        }
    }
}
