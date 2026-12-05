import io.ql.little.core.*;
import io.ql.little.sub.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Native syntax/absent-runtime queries only. Never starts either core or a VPN. */
public final class NativeConfigTest {
    public static void main(String[] args) throws Exception {
        LeafBridge.Api leaf = LeafBridge.load(args[0]);
        int leafCount = 0, protocolCount = 0, protocolSkipped = 0, negativeCount = 0;
        boolean protocolPresent = Files.isRegularFile(Paths.get(args[0], "libprotocol.so"));
        if (args.length > 2 && args[2].equals("--require-protocol") && !protocolPresent)
            throw new AssertionError("protocol library required for this check");
        ProtocolBridge.Api protocol = protocolPresent ? ProtocolBridge.load(args[0]) : null;
        List<Path> paths = new ArrayList<Path>();
        try (java.util.stream.Stream<Path> files = Files.list(Paths.get(args[1]))) { files.forEach(paths::add); }
        Collections.sort(paths);
        for (Path path : paths) {
            String filename = path.getFileName().toString();
            if (!filename.endsWith(".json")) continue;
            if (filename.startsWith("config-")) {
                int code = leaf.leaf_test_config(path.toString());
                if (code != 0) throw new AssertionError("Leaf synthetic parser code=" + code);
                leafCount++;
            } else if (filename.startsWith("protocol-")) {
                if (protocol == null) { protocolSkipped++; continue; }
                String json = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
                int code = protocol.little_protocol_test(json);
                if (code != 0) throw new AssertionError("protocol synthetic parser code=" + code);
                protocolCount++;
                Map<String,Object> config = Json.parseObject(json);
                if (Boolean.TRUE.equals(config.get("SkipCertVerify")) || Boolean.TRUE.equals(config.get("DisableSNI"))) {
                    config.put("AllowInsecure", false);
                    if (protocol.little_protocol_test(Data.json(config)) == 0)
                        throw new AssertionError("native strict policy must reject insecure declaration");
                    negativeCount++;
                }
            }
        }
        if (leafCount == 0) throw new AssertionError("no synthetic Leaf configs found");
        if (protocolPresent && protocolCount == 0) throw new AssertionError("no synthetic protocol configs found");
        if (leaf.leaf_shutdown((short)32000) != 0) throw new AssertionError("unknown runtime should not stop");
        if (LeafBridge.ready(leaf, (short)32000)) throw new AssertionError("unknown runtime should not be ready");
        System.out.println("PASS native load + " + leafCount + " Leaf parses + " + protocolCount
                + " protocol parses + " + negativeCount + " native strict-policy rejections + byte bool/uint16 ABI; NO VPN, NO runtime start");
        if (protocolSkipped > 0) System.out.println("SKIPPED " + protocolSkipped + " protocol native parses: library not built/present");
        if (args.length > 3) privateParses(protocol, Paths.get(args[3]));
    }
    static void privateParses(ProtocolBridge.Api api, Path dir) throws Exception {
        if (api == null) throw new AssertionError("protocol core missing");
        for (int i = 1; i <= 5; i++) {
            int pass = 0, rejected = 0;
            Importer.Result r = Importer.parse(new String(Files.readAllBytes(dir.resolve("subscription-" + i + ".raw")), StandardCharsets.UTF_8));
            for (Node n : r.nodes) if (ProtocolConfig.uses(n) && TunnelConfig.reason(n, true).isEmpty()) {
                if (api.little_protocol_test(Data.json(ProtocolConfig.build(n, true))) == 0) pass++; else rejected++;
            }
            System.out.println("Private fixture " + i + ": " + pass + " protocol constructors accepted, " + rejected + " rejected; no network");
            if (rejected != 0 || (i <= 2 && pass != 9)) throw new AssertionError("private fixture native compatibility failure");
        }
    }
}
