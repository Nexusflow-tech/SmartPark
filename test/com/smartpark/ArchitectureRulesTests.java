package com.smartpark;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * M5 kanıtı: katmanlar arası bağımlılık yönünü kaynak koddan kontrol eder.
 * Her .java dosyasındaki "com.smartpark.<paket>" geçişleri (import ve tam ad kullanımı) toplanır
 * ve aşağıdaki izin tablosuyla karşılaştırılır. Kural bozulursa hangi dosyanın neyi kullandığı yazılır.
 *
 * Proje kökünden çalıştırılmalıdır (Eclipse ve build.ps1 varsayılanı); src/ bulunamazsa test başarısız olur.
 */
public final class ArchitectureRulesTests {

    private static final Path SOURCE_ROOT = Path.of("src", "com", "smartpark");

    /** Hangi katman hangi katmanları kullanabilir (kendisi her zaman serbest). */
    private static final Map<String, Set<String>> ALLOWED = Map.of(
            "domain", Set.of(),
            "application", Set.of("domain"),
            "infrastructure", Set.of("domain", "application"),
            "bootstrap", Set.of("domain", "application", "infrastructure"),
            "presentation", Set.of("domain", "application", "infrastructure", "bootstrap"));

    private static final Pattern PROJECT_REF = Pattern.compile("com\\.smartpark\\.([a-z]+)(?:\\.([a-z]+))?");

    private ArchitectureRulesTests() {
    }

    public static void run() {
        System.out.println("Mimari kurallar (katman bağımlılık yönü):");

        Check.test("src/ klasörü bulunur ve her katmanda kaynak dosya vardır", () -> {
            List<SourceFile> files = sources();
            for (String layer : ALLOWED.keySet()) {
                Check.isTrue(files.stream().anyMatch(f -> f.layer.equals(layer)), layer + " katmanında dosya yok");
            }
        });

        Check.test("hiçbir katman izin verilmeyen bir katmanı kullanmaz (domain hiçbir şeye bağlı değil)", () -> {
            List<String> violations = new ArrayList<>();
            for (SourceFile f : sources()) {
                for (String used : f.usedLayers) {
                    if (!used.equals(f.layer) && !ALLOWED.getOrDefault(f.layer, Set.of()).contains(used)) {
                        violations.add(f.path + " -> " + used);
                    }
                }
            }
            Check.equal(List.of(), violations, "kural ihlalleri");
        });

        Check.test("konsol ve Swing arayüzleri birbirini kullanmaz", () -> {
            List<String> violations = new ArrayList<>();
            for (SourceFile f : sources()) {
                if (f.layer.equals("presentation")) {
                    for (String ui : f.usedPresentationParts) {
                        if (!ui.equals(f.presentationPart)) {
                            violations.add(f.path + " -> presentation." + ui);
                        }
                    }
                }
            }
            Check.equal(List.of(), violations, "arayüzler arası bağımlılık");
        });

        Check.test("JDBC yalnızca infrastructure'da, Swing/AWT yalnızca presentation.swing'de kullanılır", () -> {
            List<String> violations = new ArrayList<>();
            for (SourceFile f : sources()) {
                if (f.text.contains("java.sql") && !f.layer.equals("infrastructure")) {
                    violations.add(f.path + " -> java.sql");
                }
                boolean swing = f.text.contains("javax.swing") || f.text.contains("java.awt");
                if (swing && !(f.layer.equals("presentation") && "swing".equals(f.presentationPart))) {
                    violations.add(f.path + " -> javax.swing/java.awt");
                }
            }
            Check.equal(List.of(), violations, "teknoloji sızıntısı");
        });
    }

    private record SourceFile(Path path, String layer, String presentationPart, Set<String> usedLayers,
                              Set<String> usedPresentationParts, String text) {
    }

    private static List<SourceFile> sources() throws IOException {
        if (!Files.isDirectory(SOURCE_ROOT)) {
            throw new AssertionError(SOURCE_ROOT.toAbsolutePath() + " bulunamadı; testi proje kökünden çalıştırın");
        }
        List<SourceFile> result = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(SOURCE_ROOT)) {
            for (Path p : walk.filter(x -> x.toString().endsWith(".java")).sorted().toList()) {
                Path rel = SOURCE_ROOT.relativize(p);
                String layer = rel.getName(0).toString();
                String part = layer.equals("presentation") && rel.getNameCount() > 2 ? rel.getName(1).toString() : null;
                String text = Files.readString(p, StandardCharsets.UTF_8);
                Set<String> layers = new TreeSet<>();
                Set<String> uiParts = new TreeSet<>();
                for (String line : text.split("\n")) {
                    if (line.startsWith("package ")) {
                        continue;
                    }
                    Matcher m = PROJECT_REF.matcher(line);
                    while (m.find()) {
                        layers.add(m.group(1));
                        if (m.group(1).equals("presentation") && m.group(2) != null) {
                            uiParts.add(m.group(2));
                        }
                    }
                }
                result.add(new SourceFile(rel, layer, part, layers, uiParts, text));
            }
        }
        return result;
    }
}
