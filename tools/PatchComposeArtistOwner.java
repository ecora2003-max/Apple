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

/** Original Artist Compose models, lazy intervals and actual action modifiers. */
class PatchComposeArtistOwner {
    private static final String BRIDGE = "Ltv/applemusic/navigation/compose/ArtistContentOwner;->";
    private static final String INVOKE = "->invoke(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;";
    private static final String CONSTRUCT = "Lla/C0;-><init>(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Lpi/a;Lpi/a;Lpi/a;ZZZLjava/lang/String;Lpi/a;I)V";
    private static final String ACTIONS = "Lla/I0;->c(LO0/i$a;Lnh/w;ZJLpi/a;Lpi/a;Lpi/a;ZZLz0/m;I)V";
    private static final String CLICKABLE = "LK/S;->c(LO0/i;ZLjava/lang/String;Lw1/l;Lpi/a;I)LO0/i;";
    private static final String ARTIST_BODY = "Lla/M;->c(Lcom/apple/android/music/profiles2/ArtistViewModel;Lcom/apple/android/music/collection/mediaapi/controller/b;Lcom/apple/android/music/mediaapi/models/MediaEntity;Lla/s2;ZLjava/lang/String;Ljava/lang/String;Ljava/lang/String;Lnh/w;Lla/d;Lz0/m;I)V";
    private static final String LAZY_COLUMN = "LU/d;->a(LO0/i;LU/P;LS/K0;LS/d$m;LO0/e$a;LO/C;ZLK/V0;Lpi/l;Lz0/m;II)V";
    private static final String SONG = "Lla/x1;->a(LO0/i;ILjava/util/List;LW8/d;ZLjava/lang/String;Lpi/q;Lpi/p;ZLz0/m;I)V";
    private static final String COMBINED = "LK/S;->d(LO0/i;LQ/k;Lw0/G3;ZLpi/a;Lpi/a;I)LO0/i;";
    private static final String STACKED = "LRb/S3;->a(LU/H;LO0/i;LO0/i;Ljava/lang/String;Ljava/util/List;Ljava/lang/String;LQb/C;IFLpi/a;Lpi/q;Lpi/p;I)V";
    private static final String DECLARE_ITEMS = "LU/H;->c(LU/H;ILpi/l;LH0/h;I)V";
    private static final String TITLE_ROW = "LRb/Z3;->a(LO0/i;Ljava/lang/String;LRb/V3;ZLpi/a;Lz0/m;II)V";
    private static final String ACTION_BUTTON = "LRb/c0;->a(LO0/i;LO0/i;FZLpi/a;JJFILa1/j;LH0/h;Lz0/m;II)V";

    public static void main(String[] args) throws Exception {
        if (args.length != 4) throw new IllegalArgumentException("Usage: old-classes2.dex old-classes3.dex new-classes2.dex new-classes3.dex");
        try (DexFile model = DexFile.read(Files.readAllBytes(Path.of(args[0])));
                DexFile component = DexFile.read(Files.readAllBytes(Path.of(args[1])))) {
            install(model, "Lla/T;" + INVOKE, 26, 0xd7, CONSTRUCT,
                    Opcode.INVOKE_DIRECT_RANGE, 6, 21, true,
                    "invoke-static {v0, v6}, " + BRIDGE + "header(Ljava/lang/Object;Ljava/lang/Object;)V");
            install(model, "Lla/U;" + INVOKE, 28, 0xdc, CONSTRUCT,
                    Opcode.INVOKE_DIRECT_RANGE, 7, 22, true,
                    "invoke-static {v0, v7}, " + BRIDGE + "header(Ljava/lang/Object;Ljava/lang/Object;)V");
            String rendered = "invoke-static {v0, v6, v7, v8}, " + BRIDGE
                    + "renderActions(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V";
            install(model, "Lla/I0;->d(Lla/C0;Lnh/w;LO0/i$a;Lz0/m;I)V", 41, 0x227,
                    ACTIONS, Opcode.INVOKE_STATIC_RANGE, 1, 12, false, rendered);
            install(model, "Lla/I0;->f(Lla/C0;Lnh/w;FLz0/m;I)V", 43, 0x24b,
                    ACTIONS, Opcode.INVOKE_STATIC_RANGE, 1, 12, false, rendered);
            install(component, ACTION_BUTTON, 40, 0x21f, CLICKABLE,
                    Opcode.INVOKE_STATIC_RANGE, 4, 9, false,
                    "invoke-static {v4, v8, v1, v5}, " + BRIDGE
                    + "decorate(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Z)Ljava/lang/Object;"
                    + "\n    move-result-object v4\n    check-cast v4, LO0/i;");
            install(model, ARTIST_BODY, 60, 0x55c,
                    LAZY_COLUMN, Opcode.INVOKE_STATIC_RANGE, 6, 17, false,
                    "invoke-static {v7, v14}, " + BRIDGE + "attachState(Ljava/lang/Object;Ljava/lang/Object;)V");
            String declarations = "Lla/z;->invoke(Ljava/lang/Object;)Ljava/lang/Object;";
            insert(model, declarations, 44, 0x706, Opcode.RETURN_OBJECT, null,
                    new int[]{0}, "    return-object v0", false,
                    "move-object/from16 v1, p1\n    invoke-static {v1}, " + BRIDGE + "completeContent(Ljava/lang/Object;)V");
            insert(model, declarations, 44, 0x4,
                    Opcode.CHECK_CAST, "LU/H;", new int[]{1}, "    check-cast v1, LU/H;", true,
                    "invoke-static {v0, v1}, " + BRIDGE + "beginContent(Ljava/lang/Object;Ljava/lang/Object;)V");
            install(model, SONG, 38, 0x1b4, COMBINED, Opcode.INVOKE_STATIC_RANGE, 11, 17, false,
                    "move-object/from16 v5, v16\n    invoke-static {v11, v5, v6}, " + BRIDGE
                    + "decorateTrack(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"
                    + "\n    move-result-object v11\n    check-cast v11, LO0/i;\n    const/4 v5, 0x0");
            insert(component, STACKED, 29, 0x89, Opcode.INVOKE_STATIC, DECLARE_ITEMS,
                    new int[]{0, 8, 9, 2, 13}, "    invoke-static {v0, v8, v9, v2, v13}, " + DECLARE_ITEMS, false,
                    "invoke-static {v0, v9, v1}, " + BRIDGE
                    + "tracks(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V");
            String constructTitle = "LRb/N3;-><init>(LO0/i;Ljava/lang/String;Lpi/a;)V";
            insert(component, STACKED, 29, 0x5b, Opcode.INVOKE_DIRECT, constructTitle,
                    new int[]{13, 3, 1, 2}, "    invoke-direct {v13, v3, v1, v2}, " + constructTitle, true,
                    "invoke-static {v0, v13}, " + BRIDGE + "title(Ljava/lang/Object;Ljava/lang/Object;)V");
            install(component, "LRb/N3;" + INVOKE, 12, 0x32, TITLE_ROW, Opcode.INVOKE_STATIC_RANGE, 0, 7, false,
                    "invoke-static {v0, v4, v5}, " + BRIDGE
                    + "decorateTitle(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"
                    + "\n    move-result-object v0\n    check-cast v0, LO0/i;");
            write(model, args[2]);
            write(component, args[3]);
        }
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
            throw new IllegalStateException("Unexpected Artist renderer contract: " + signature);
        }
        DexInstruction anchor = null;
        Iterator<DexInstruction> instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction next = instructions.next();
            if (next.getAddress() == pc) anchor = next;
        }
        if (anchor == null || !anchor.is(opcode) || key != null && !key.equals(String.valueOf(anchor.getKey()))
                || !Arrays.equals(anchor.getRegisters(), expectedRegisters)) {
            throw new IllegalStateException("Unexpected Artist renderer instruction: " + signature + " at " + pc);
        }
        String smali = method.toSmaliString();
        int location = smali.indexOf(marker);
        if (location < 0 || smali.indexOf(marker, location + 1) >= 0 || smali.contains(insertion)) {
            throw new IllegalStateException("Missing, ambiguous or already patched artist renderer: " + signature);
        }
        if (after) location += marker.length();
        String text = (after ? "\n" : "") + "    " + insertion + "\n";
        DexClass owner = method.getDexClass();
        method.removeSelf();
        owner.parseMethod(SmaliReader.of(smali.substring(0, location) + text + smali.substring(location))).clearDebug();
    }
}
