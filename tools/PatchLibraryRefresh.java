import com.reandroid.dex.common.AccessFlag;
import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.MethodKey;
import com.reandroid.dex.key.TypeKey;
import com.reandroid.dex.key.TypeListKey;
import com.reandroid.dex.model.DexClass;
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
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.zip.ZipFile;

/** Inserts the Mediathek TV refresh menu model into the verified 7.0.0 Compose call site. */
class PatchLibraryRefresh {
    private static final String BASIS_SHA256 =
            "9f9c5ccf9920b18e5a89a936425eb29683148d02a7d95f2838c0aeac79ced244";
    private static final MethodKey FRAGMENT = MethodKey.parse(
            "Lcom/apple/android/music/library3/LibraryComposeContentFragment;->v1(Ljava/util/List;Lz0/m;I)V");
    private static final MethodKey COMPOSE_ACTIONS = MethodKey.parse(
            "LAa/C;->o(LO0/i;LS/I0;Ljava/util/List;Lz0/m;II)V");
    private static final MethodKey APPEND_REFRESH = MethodKey.parse(
            "Ltv/applemusic/navigation/library/LibraryRefreshAction;->append(Ljava/lang/Object;Ljava/util/List;)Ljava/util/List;");
    private static final TypeKey REFRESH_CALLBACK = TypeKey.parse("LN5/A;");
    private static final TypeListKey CALLBACK_INTERFACES = TypeListKey.create(TypeKey.parse("Lpi/a;"));
    private static final String[] PUBLIC_CONTRACTS = {
            "LAa/C$d;-><init>(Ljava/lang/String;ILV0/z;Lpi/l;Lpi/a;)V",
            "LN5/A;-><init>(Ljava/lang/Object;I)V",
            "LN5/A;->invoke()Ljava/lang/Object;",
            "Landroidx/fragment/app/n;->getContext()Landroid/content/Context;",
            "Lcom/apple/android/music/common/BaseActivityFragment;->getLibraryViewModel()Lcom/apple/android/music/library2/LibraryViewModel;",
            "Lcom/apple/android/music/library2/LibraryViewModel;->getLibraryRefreshingState()LRj/x0;",
            "LRj/x0;->getValue()Ljava/lang/Object;",
    };
    private static final int ORIGINAL_CALL_ADDRESS = 0x412;
    private static final int FRAGMENT_REGISTER = 0;
    private static final int MENU_REGISTER = 7;
    private static final int[] CALL_REGISTERS = {4, 5, 6, 7, 8, 9, 10};

    public static void main(String[] args) throws Exception {
        if (args.length != 2) {
            throw new IllegalArgumentException("Usage: PatchLibraryRefresh TV-basis.apk output.dex");
        }
        Path output = Path.of(args[1]);
        try (ZipFile basis = new ZipFile(args[0])) {
            byte[] original;
            try (InputStream input = basis.getInputStream(basis.getEntry("classes2.dex"))) {
                original = input.readAllBytes();
            }
            String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(original));
            if (!BASIS_SHA256.equals(hash)) {
                throw new IllegalArgumentException("Expected exactly the verified TV compatibility classes2.dex");
            }
            verifyPublicContracts(basis);
            try (DexFile dex = DexFile.read(original)) {
                patch(dex);
                writeNewDex(dex, output);
            }
        }
    }

    private static void verifyPublicContracts(ZipFile basis) throws Exception {
        Set<MethodKey> unresolved = new LinkedHashSet<>();
        for (String descriptor : PUBLIC_CONTRACTS) {
            unresolved.add(MethodKey.parse(descriptor));
        }
        boolean verifiedCallback = false;
        for (String name : new String[]{"classes.dex", "classes2.dex", "classes3.dex", "classes4.dex"}) {
            try (InputStream input = basis.getInputStream(basis.getEntry(name)); DexFile dex = DexFile.read(input)) {
                unresolved.removeIf(key -> {
                    DexMethod method = dex.getDeclaredMethod(key);
                    return method != null && method.hasAccessFlag(AccessFlag.PUBLIC);
                });
                DexClass callback = dex.getDexClass(REFRESH_CALLBACK);
                if (callback != null) {
                    verifiedCallback = CALLBACK_INTERFACES.equals(callback.getInterfacesKey());
                }
            }
        }
        if (!unresolved.isEmpty() || !verifiedCallback) {
            throw new IllegalStateException("Library refresh reflection contracts do not match: " + unresolved);
        }
    }

    private static void patch(DexFile dex) {
        DexMethod method = dex.getDeclaredMethod(FRAGMENT);
        if (method == null || method.getRegistersCount() != 31) {
            throw new IllegalStateException("Missing pinned library Compose method");
        }
        DexInstruction call = uniqueCall(method);
        if (call.getAddress() != ORIGINAL_CALL_ADDRESS || !call.is(Opcode.INVOKE_VIRTUAL_RANGE)
                || !Arrays.equals(call.getRegisters(), CALL_REGISTERS)) {
            throw new IllegalStateException("Library action list call does not match the pinned code");
        }

        DexInstruction append = call.createPrevious(false, Opcode.INVOKE_STATIC);
        append.setRegisters(new int[]{FRAGMENT_REGISTER, MENU_REGISTER});
        append.setKey(APPEND_REFRESH);
        DexInstruction result = append.createNext(Opcode.MOVE_RESULT_OBJECT);
        result.setRegister(MENU_REGISTER);

        dex.refreshFull();
        checkInsertion(dex.getDeclaredMethod(FRAGMENT));
    }

    private static DexInstruction uniqueCall(DexMethod method) {
        Iterator<DexInstruction> calls = method.getInstructionsIfMethodKey(COMPOSE_ACTIONS::equals);
        if (!calls.hasNext()) {
            throw new IllegalStateException("Missing native library action renderer");
        }
        DexInstruction call = calls.next();
        if (calls.hasNext()) {
            throw new IllegalStateException("Ambiguous native library action renderer");
        }
        return call;
    }

    private static void checkInsertion(DexMethod method) {
        Iterator<DexInstruction> instructions = method.getInstructions();
        DexInstruction previous = null;
        DexInstruction previousPrevious = null;
        while (instructions.hasNext()) {
            DexInstruction instruction = instructions.next();
            if (COMPOSE_ACTIONS.equals(instruction.getKeyAsMethod())) {
                if (previous == null || !previous.is(Opcode.MOVE_RESULT_OBJECT)
                        || previous.getRegister() != MENU_REGISTER || previousPrevious == null
                        || !previousPrevious.is(Opcode.INVOKE_STATIC)
                        || !APPEND_REFRESH.equals(previousPrevious.getKeyAsMethod())
                        || !Arrays.equals(previousPrevious.getRegisters(), new int[]{FRAGMENT_REGISTER, MENU_REGISTER})
                        || !Arrays.equals(instruction.getRegisters(), CALL_REGISTERS)) {
                    throw new IllegalStateException("Library refresh invocation failed structural verification");
                }
                return;
            }
            previousPrevious = previous;
            previous = instruction;
        }
        throw new IllegalStateException("Library action renderer disappeared after inserting refresh");
    }

    private static void writeNewDex(DexFile dex, Path output) throws Exception {
        boolean created = false;
        try {
            try (OutputStream stream = Files.newOutputStream(output, StandardOpenOption.CREATE_NEW,
                    StandardOpenOption.WRITE)) {
                created = true;
                dex.write(stream);
            }
        } catch (Exception failure) {
            if (created) {
                Files.deleteIfExists(output);
            }
            throw failure;
        }
    }
}
