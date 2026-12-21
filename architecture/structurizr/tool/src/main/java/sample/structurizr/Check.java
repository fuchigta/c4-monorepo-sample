package sample.structurizr;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import com.structurizr.Workspace;
import com.structurizr.dsl.IdentifiersRegister;
import com.structurizr.dsl.StructurizrDslParser;
import com.structurizr.export.Diagram;
import com.structurizr.export.mermaid.MermaidDiagramExporter;
import com.structurizr.export.plantuml.C4PlantUMLExporter;
import com.structurizr.model.Element;
import com.structurizr.model.Relationship;
import com.structurizr.util.WorkspaceUtils;
import com.structurizr.view.View;

/**
 * workspace.dsl を公式の Structurizr DSL パーサで読み、次を行う。
 * <ol>
 *   <li>パース（構文・識別子・関係の検証。!adrs / !docs の取り込みを含む）</li>
 *   <li>リンク検査: 要素・関係の url と properties のうち、リポジトリの URL（REPO_URL）で始まるものを
 *       ローカルのファイルに読み替えて実在を確かめる</li>
 *   <li>書き出し: workspace.json、ビューごとの Mermaid（.mmd）と C4-PlantUML（.puml）、Mermaid で描く index.html</li>
 *   <li>識別子の書き出し: DSL の識別子で表した要素と関係（identifiers.json）。LikeC4 版との突き合わせ
 *       （scripts/check-c4-sync.mjs）が読む</li>
 * </ol>
 * 使い方: {@code mvn -q exec:java -Dexec.args="<workspace.dsl> <repo root> <出力先>"}
 */
public final class Check {

    /** workspace.dsl の !const REPO_URL と同じ値。 */
    private static final String REPO_URL = "https://git.example.com/c4-monorepo-sample/blob/main";

    public static void main(String[] args) throws Exception {
        File dsl = new File(args.length > 0 ? args[0] : "../workspace.dsl");
        Path repoRoot = Path.of(args.length > 1 ? args[1] : "../../..").toAbsolutePath().normalize();
        Path out = Path.of(args.length > 2 ? args[2] : "../build").toAbsolutePath().normalize();

        // パースに失敗したとき、前回の identifiers.json で突き合わせてしまわないように先に消す
        Files.deleteIfExists(out.resolve("identifiers.json"));
        StructurizrDslParser parser = new StructurizrDslParser();
        parser.parse(dsl); // 失敗すれば StructurizrDslParserException（行番号つき）で終わる
        Workspace workspace = parser.getWorkspace();

        summarize(workspace);
        List<String> broken = checkLinks(workspace, repoRoot);
        export(workspace, out);
        writeIdentifiers(parser.getIdentifiersRegister(), workspace, out);

        if (!broken.isEmpty()) {
            System.err.println("リンク切れ " + broken.size() + " 件:");
            broken.forEach(b -> System.err.println("  " + b));
            System.exit(1);
        }
        System.out.println("OK: パース・リンク検査・書き出し（" + out + "）");
    }

    private static void summarize(Workspace w) {
        var m = w.getModel();
        var v = w.getViews();
        System.out.printf("人 %d / ソフトウェアシステム %d / コンテナ %d / デプロイメントノード（最上位） %d / 関係 %d%n",
                m.getPeople().size(), m.getSoftwareSystems().size(),
                m.getSoftwareSystems().stream().mapToInt(s -> s.getContainers().size()).sum(),
                m.getDeploymentNodes().size(), m.getRelationships().size());
        System.out.printf("ビュー: システムコンテキスト %d / コンテナ %d / デプロイメント %d / 動的 %d%n",
                v.getSystemContextViews().size(), v.getContainerViews().size(),
                v.getDeploymentViews().size(), v.getDynamicViews().size());
        var docs = w.getDocumentation();
        System.out.printf("取り込み: ADR %d 件（!adrs）/ ドキュメント節 %d 件（!docs）%n",
                docs.getDecisions().size(), docs.getSections().size());
        docs.getDecisions().forEach(d -> System.out.printf("  ADR %s [%s] %s%n", d.getId(), d.getStatus(), d.getTitle()));
    }

    private static List<String> checkLinks(Workspace w, Path repoRoot) {
        Map<String, String> links = new TreeMap<>(); // 出どころ → URL
        Collection<Element> elements = w.getModel().getElements();
        for (Element e : elements) {
            add(links, e.getCanonicalName() + " url", e.getUrl());
            e.getProperties().forEach((k, val) -> add(links, e.getCanonicalName() + " " + k, val));
        }
        for (Relationship r : w.getModel().getRelationships()) {
            add(links, r.getSource().getName() + " -> " + r.getDestination().getName() + " url", r.getUrl());
        }
        List<String> broken = new ArrayList<>();
        int checked = 0;
        for (var entry : links.entrySet()) {
            String url = entry.getValue();
            if (!url.startsWith(REPO_URL + "/")) {
                continue; // 外部 URL は見ない
            }
            checked++;
            String relative = url.substring(REPO_URL.length() + 1).replaceFirst("#.*$", "");
            if (!Files.exists(repoRoot.resolve(relative))) {
                broken.add(entry.getKey() + " → " + relative);
            }
        }
        System.out.printf("リンク検査: リポジトリ内リンク %d 件を確認%n", checked);
        return broken;
    }

    private static void add(Map<String, String> links, String key, String url) {
        if (url != null && !url.isBlank()) {
            links.put(key, url);
        }
    }

    private static void export(Workspace w, Path out) throws Exception {
        Files.createDirectories(out);
        WorkspaceUtils.saveWorkspaceToJson(w, out.resolve("workspace.json").toFile());

        StringBuilder sections = new StringBuilder();
        for (Diagram d : new MermaidDiagramExporter().export(w)) {
            write(out.resolve(d.getKey() + ".mmd"), d.getDefinition());
            View view = d.getView();
            sections.append("<section><h2>").append(escape(view.getName())).append("</h2>")
                    .append("<p>").append(escape(view.getDescription() == null ? "" : view.getDescription())).append("</p>")
                    .append("<pre class=\"mermaid\">").append(escape(d.getDefinition())).append("</pre></section>\n");
        }
        for (Diagram d : new C4PlantUMLExporter().export(w)) {
            write(out.resolve(d.getKey() + ".puml"), d.getDefinition());
        }
        write(out.resolve("index.html"), """
                <!doctype html>
                <html lang="ja">
                <head><meta charset="utf-8"><title>%s（Structurizr DSL → Mermaid）</title>
                <style>body{font-family:system-ui,sans-serif;max-width:90rem;margin:auto;padding:1rem}section{margin-bottom:3rem}</style></head>
                <body>
                <h1>%s</h1>
                <p>architecture/structurizr/workspace.dsl を structurizr-export の Mermaid 書き出しで描いたもの（tool/ が生成）。</p>
                %s
                <script type="module">
                  import mermaid from "mermaid";
                  mermaid.initialize({ startOnLoad: true, securityLevel: "antiscript" });
                </script>
                </body></html>
                """.formatted(escape(w.getName()), escape(w.getName()), sections));
    }

    /**
     * DSL の識別子（hierarchical）で要素と関係を書き出す。関係は DSL に書いたものだけで、Structurizr が足す
     * 暗黙の関係やデプロイメントへの複製（linkedRelationshipId を持つもの）は含めない。
     */
    private static void writeIdentifiers(IdentifiersRegister ids, Workspace w, Path out) throws IOException {
        List<String> elements = new ArrayList<>();
        for (String id : new TreeSet<>(ids.getElementIdentifiers())) {
            elements.add(quote(id));
        }
        List<String> relationships = new ArrayList<>();
        for (Relationship r : w.getModel().getRelationships()) {
            if (r.getLinkedRelationshipId() == null) {
                relationships.add(quote(ids.findIdentifier(r.getSource()) + " -> " + ids.findIdentifier(r.getDestination())));
            }
        }
        relationships.sort(null);
        write(out.resolve("identifiers.json"), "{\"elements\": [" + String.join(", ", elements)
                + "],\n \"relationships\": [" + String.join(", ", relationships) + "]}\n");
    }

    private static String quote(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static void write(Path path, String content) throws IOException {
        Files.writeString(path, content, StandardCharsets.UTF_8);
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
