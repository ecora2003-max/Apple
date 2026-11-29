import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.MethodKey;
import com.reandroid.dex.model.DexClass;
import com.reandroid.dex.model.DexFile;
import com.reandroid.dex.model.DexInstruction;
import com.reandroid.dex.model.DexMethod;
import com.reandroid.dex.smali.SmaliReader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Iterator;
import java.util.stream.IntStream;

/** Binds the original Compose album header and native Paging track controls. */
class PatchComposeAlbumOwner {
    private static final String BRIDGE = "Ltv/applemusic/navigation/compose/AlbumComposeOwner;->";
    private static final String CALLBACKS = "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;";
    private static final String HEADER = "Lcom/apple/android/music/collection2/fragment/AlbumPageFragment;->w1(LB7/e;LA7/a$a;Ljava/util/List;Lt7/e;LU/P;FLnh/w;Lz0/m;I)V";
    private static final String BUTTONS = "Lv7/s;->b(LO0/i$a;Ls7/b;Lcom/apple/android/music/collection/mediaapi/viewmodel/b;LB7/c;Lnh/w;JLS/d$e;FLz0/m;I)V";
    private static final String NOTES = "Lv7/F;->b(LO0/i;Lz1/b;Lv7/G;Lcom/apple/android/music/collection2/fragment/d;Lz0/m;I)V";
    private static final String LIST = "Ly7/p;->invoke(Ljava/lang/Object;)Ljava/lang/Object;";
    private static final String OBJECT4 = "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V";
    private static final String TRACK = "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;";

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: old-classes2.dex new-classes2.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            install(dex, HEADER, 78, 0x3fb,
                    "LB7/c;-><init>(LK/I0;Lcom/apple/android/music/collection2/fragment/d;Lpi/a;Lpi/a;Lpi/a;)V",
                    Opcode.INVOKE_DIRECT_RANGE, 26, 31, true,
                    "invoke-static/range {v26 .. v26}, " + BRIDGE + "header(Ljava/lang/Object;)V");
            // Insert in reverse address order. Later original anchors retain their pinned PCs.
            install(dex, BUTTONS, 33, 0x1ae,
                    "Ls7/s;->a(LO0/i;LO0/i;Lnh/w;Lcom/apple/android/music/collection/mediaapi/viewmodel/b;Ls7/b;Lpi/a;Lz0/m;I)V",
                    Opcode.INVOKE_STATIC_RANGE, 0, 7, false, decorate("action", 1, 8, 6));
            install(dex, BUTTONS, 33, 0x178, "Ls7/s;->c(IJLO0/i;Lpi/a;Lz0/m;)V",
                    Opcode.INVOKE_STATIC_RANGE, 12, 17, false, decorate("play", 15, 8, 4));
            install(dex, BUTTONS, 33, 0x157, "Ls7/s;->d(LO0/i;Lnh/w;Ls7/b;Lpi/a;Lz0/m;I)V",
                    Opcode.INVOKE_STATIC_RANGE, 0, 5, false, decorate("shuffle", 0, 8, 4));
            install(dex, "Lv7/E;->invoke" + CALLBACKS, 31, 0xd0,
                    "LK/S;->c(LO0/i;ZLjava/lang/String;Lw1/l;Lpi/a;I)LO0/i;",
                    Opcode.INVOKE_STATIC_RANGE, 7, 12, false, decorate("link", 7, 11, 2));
            install(dex, NOTES, 24, 0xc9,
                    "LRb/U0;->a(LO0/i;Lz1/b;JJJILz1/X;Lpi/a;Lz0/m;II)V",
                    Opcode.INVOKE_STATIC_RANGE, 4, 17, false, decorate("link", 4, 14, 15));
            install(dex, "Lcom/apple/android/music/collection2/fragment/AlbumPageFragment;->v1(LU/P;LS/K0;LH0/h;LH0/h;Lpi/p;Lpi/l;Lz0/m;I)V",
                    38, 0x27d,
                    "Ly7/o;->b(LO0/i$a;LS/K0;LU/P;LRj/g;Lz0/p0;LD7/q;LD7/r;ZLt7/h;Lpi/l;Lpi/p;Lpi/p;LH0/h;LH0/h;Lpi/p;Lpi/l;LH0/h;Lz0/m;II)V",
                    Opcode.INVOKE_STATIC_RANGE, 9, 28, false,
                    "move-object/from16 v3, v18\n    invoke-static {v1, v11, v12, v3}, " + BRIDGE + "attachState" + OBJECT4);
            String related = "Lpi/l;->invoke(Ljava/lang/Object;)Ljava/lang/Object;";
            insert(dex, LIST, 23, 0xc3, Opcode.INVOKE_INTERFACE, related, new int[]{0, 1},
                    "    invoke-interface {v0, v1}, " + related, true,
                    "invoke-static {v1}, " + BRIDGE + "completeList(Ljava/lang/Object;)V");
            String interval = "LU/H;->g(ILpi/l;Lpi/l;LH0/h;)V";
            insert(dex, LIST, 23, 0x8f, Opcode.INVOKE_INTERFACE, interval, new int[]{1, 2, 6, 7, 3},
                    "    invoke-interface {v1, v2, v6, v7, v3}, " + interval, false,
                    "invoke-static {v0, v1, v6, v2}, " + BRIDGE
                            + "declareTracks(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;I)V");
            install(dex, "Ly7/E;->f(LO0/i;Ly7/F;Ly7/O;LD7/h;LRb/C5;Lpi/l;Lz0/m;I)LO0/i;",
                    24, 0xf0, "LK/S;->d(LO0/i;LQ/k;Lw0/G3;ZLpi/a;Lpi/a;I)LO0/i;",
                    Opcode.INVOKE_STATIC_RANGE, 7, 13, false,
                    "invoke-static {v7, v1, v3, v0, v4}, " + BRIDGE + "track" + TRACK
                            + "\n    move-result-object v7\n    check-cast v7, LO0/i;");
            insert(dex, "Lcom/apple/android/music/collection2/fragment/p;->invoke" + CALLBACKS,
                    7, 0x54, Opcode.AND_INT_LIT8, null, new int[]{3, 6}, "    and-int/lit8 p0, p3, 0xe", false,
                    "invoke-static {p1, p0, v2, p2}, " + BRIDGE
                            + "fullAlbum(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"
                            + "\n    move-result-object p1\n    check-cast p1, LO0/i;");
            write(dex, args[1]);
        }
    }

    private static String decorate(String method, int modifier, int source, int composer) {
        return "invoke-static {v" + modifier + ", v" + source + ", v" + composer + "}, " + BRIDGE
                + method + CALLBACKS + "\n    move-result-object v" + modifier + "\n    check-cast v" + modifier + ", LO0/i;";
    }

    private static void write(DexFile dex, String destination) throws Exception {
        dex.refreshFull();
        try (var output = Files.newOutputStream(Path.of(destination), StandardOpenOption.CREATE_NEW)) {
            dex.write(output);
        }
    }

    private static void install(DexFile dex, String signature, int registers, int pc,
            String anchor, Opcode opcode, int start, int end, boolean after, String insertion) throws Exception {
        String marker = "    " + (opcode == Opcode.INVOKE_STATIC_RANGE ? "invoke-static/range" : "invoke-direct/range")
                + " {v" + start + " .. v" + end + "}, " + anchor;
        insert(dex, signature, registers, pc, opcode, anchor, IntStream.rangeClosed(start, end).toArray(),
                marker, after, insertion);
    }

    private static void insert(DexFile dex, String signature, int registers, int pc, Opcode opcode,
            String key, int[] expectedRegisters, String marker, boolean after, String insertion) throws Exception {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(signature));
        if (method == null || method.getRegistersCount() != registers) {
            throw new IllegalStateException("Unexpected album renderer contract: " + signature);
        }
        DexInstruction anchor = null;
        Iterator<DexInstruction> instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction next = instructions.next();
            if (next.getAddress() == pc) anchor = next;
        }
        if (anchor == null || !anchor.is(opcode) || key != null && !key.equals(String.valueOf(anchor.getKey()))
                || !Arrays.equals(anchor.getRegisters(), expectedRegisters)) {
            throw new IllegalStateException("Unexpected album renderer instruction: " + signature + " at " + pc);
        }
        String smali = method.toSmaliString();
        int location = smali.indexOf(marker);
        if (location < 0 || smali.indexOf(marker, location + 1) >= 0 || smali.contains(insertion)) {
            throw new IllegalStateException("Missing, ambiguous or already patched album renderer: " + signature);
        }
        if (after) location += marker.length();
        String text = (after ? "\n" : "") + "    " + insertion + "\n";
        DexClass owner = method.getDexClass();
        method.removeSelf();
        owner.parseMethod(SmaliReader.of(smali.substring(0, location) + text + smali.substring(location))).clearDebug();
    }
}
