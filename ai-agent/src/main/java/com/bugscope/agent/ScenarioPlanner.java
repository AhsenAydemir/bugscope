package com.bugscope.agent;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Gemini'ye sorulacak sorulari hazirlar, cevaplari Java nesnelerine cevirir. */
class ScenarioPlanner {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Pattern RULE_ID = Pattern.compile("(?m)^- (K\\d+):");

    private static final String STEPS_SCHEMA = """
            {"type":"array","items":{"type":"object",
              "properties":{
                "islem":{"type":"string","enum":["GIRIS","CIKIS","SAYFA_AC","YAZ","SEC","TIKLA","GORUNUR","GORUNMEZ",
                  "METIN_ICERIR","SAYFADA_YAZAR","SAYFADA_YAZMAZ","SECENEK_VAR","SECENEK_YOK"]},
                "hedef":{"type":"string"},
                "deger":{"type":"string"}},
              "required":["islem","hedef","deger"]}}""";

    private static final String PLAN_SCHEMA = """
            {"type":"object","properties":{
              "eksikler":{"type":"array","items":{"type":"object",
                "properties":{"kural":{"type":"string"},"aciklama":{"type":"string"},
                  "oncelik":{"type":"string","enum":["YUKSEK","ORTA","DUSUK"]}},
                "required":["kural","aciklama","oncelik"]}},
              "senaryolar":{"type":"array","items":{"type":"object",
                "properties":{"kural":{"type":"string"},"baslik":{"type":"string"},"neden":{"type":"string"},
                  "adimlar":%s},
                "required":["kural","baslik","neden","adimlar"]}}},
             "required":["eksikler","senaryolar"]}""".formatted(STEPS_SCHEMA);

    private static final String EVALUATION_SCHEMA = """
            {"type":"object","properties":{
              "degerlendirmeler":{"type":"array","items":{"type":"object",
                "properties":{"senaryoNo":{"type":"integer"},
                  "kosul":{"type":"string"},
                  "karar":{"type":"string","enum":["SENARYO_HATALI","UYGULAMA_HATALI"]},
                  "aciklama":{"type":"string"},
                  "onem":{"type":"string","enum":["CRITICAL","HIGH","MEDIUM","LOW"]},
                  "duzeltilmisAdimlar":%s},
                "required":["senaryoNo","kosul","karar","aciklama","onem","duzeltilmisAdimlar"]}}},
             "required":["degerlendirmeler"]}""".formatted(STEPS_SCHEMA);

    private static final String STEP_GUIDE = """
            Adımlarda sadece şu işlemler kullanılabilir (hedef = eleman id'si, # işareti olmadan):
            - GIRIS: deger = admin, developer veya tester. Giriş sayfasını açar, doğru şifreyle giriş yapar.
            - CIKIS: çıkış yapar. Başka kullanıcıya geçmeden önce kullan.
            - SAYFA_AC: deger = /bugs/1 gibi uygulama içi adres.
            - YAZ: hedef alanına deger metnini yazar.
            - SEC: hedef listesinden value değeri "deger" olan seçeneği seçer (ör. status-select, REJECTED).
            - TIKLA: hedef elemana tıklar.
            - GORUNUR / GORUNMEZ: hedef eleman ekranda görünüyor / görünmüyor mu kontrol eder.
            - METIN_ICERIR: hedef elemanın metni "deger" içeriyor mu kontrol eder. Büyük-küçük harf önemlidir.
            - SAYFADA_YAZAR / SAYFADA_YAZMAZ: sayfada "deger" metni var mı / yok mu kontrol eder.
            - SECENEK_VAR / SECENEK_YOK: hedef listede value değeri "deger" olan seçenek var mı / yok mu kontrol eder.
            Kullanılmayan hedef veya deger boş metin olmalı. Her senaryo en az bir kontrolle bitmeli.
            Hatanın güncel durumu, gizli bug-status-text elemanında OPEN gibi İngilizce yazar; METIN_ICERIR ile kontrol et.
            Ekrandaki Türkçe durum adlarını karıştırma: Çözüldü = RESOLVED, Kapalı = CLOSED. Çözülmüş hata kapalı hata değildir.
            Kuralda [ön koşul: DURUM] yazıyorsa sırayla:
              1. Hatayı izin verilen geçişlerle o duruma getir (demo hatalar başka durumda olabilir, haritadaki bug-status-text değerine bak).
              2. METIN_ICERIR ile bug-status-text içinde DURUM yazdığını kontrol et.
              3. Ancak ondan sonra kuralı dene ve sonucu ayrı bir kontrolle bitir.
            Bu kontrol yoksa senaryo kabul edilmez.
            """;

    private final GeminiClient gemini;
    private final Path projectDir;
    private final String rules;
    private final Preconditions preconditions;
    private final ScenarioValidator validator;
    private final int maxScenarios;

    ScenarioPlanner(GeminiClient gemini, Config config) throws IOException {
        this.gemini = gemini;
        this.projectDir = config.projectDir();
        this.rules = Files.readString(config.agentDir().resolve("kurallar.md"), StandardCharsets.UTF_8);
        this.preconditions = new Preconditions(rules);
        this.validator = new ScenarioValidator(ruleIds(rules), config.users().keySet(), preconditions);
        this.maxScenarios = config.maxScenarios();
    }

    Preconditions preconditions() {
        return preconditions;
    }

    static Set<String> ruleIds(String rules) {
        Set<String> ids = new LinkedHashSet<>();
        Matcher matcher = RULE_ID.matcher(rules);
        while (matcher.find()) {
            ids.add(matcher.group(1));
        }
        return ids;
    }

    /**
     * 1. soru: hangi testler eksik, hangi yeni senaryolar denenmeli?
     * Kullanilabilir senaryo az gelirse, hatalari soyleyip BIR kez daha sorar (gunluk ucretsiz sinir icin fazlasi yok).
     */
    Plan plan(String pageMap) throws GeminiUnavailableException {
        String prompt = """
                Sen bir yazılım test uzmanısın. BugScope adlı hata takip uygulamasını test ediyorsun.
                Aşağıda uygulamanın kuralları, mevcut testlerin listesi ve sayfaların haritası var.

                Görevin:
                1. eksikler: Mevcut testlerin hiç kontrol etmediği veya sadece kısmen kontrol ettiği durumları bul. En fazla 6 tane yaz. Her biri farklı bir kural için olsun.
                2. senaryolar: eksikler listesinden, önceliği en yüksek olanlar için TAM %d yeni senaryo yaz. Mevcut testleri tekrarlama. Her senaryo farklı bir kuralı denesin.
                   Senaryoyu yarım bırakma: işlem adımlarından sonra mutlaka sonuca bakan kontrol adımı olsun.

                Senaryo kuralları:
                %s
                - Her senaryodan önce uygulama temiz demo verilerle yeniden açılır; senaryolar birbirine bağlı olamaz.
                - Sadece haritada gördüğün id'leri ve sayfaları kullan.
                - Beklenen sonucu sadece kural listesinden çıkar, tahmin etme.
                - Bir kuralın engellediği işlemi denerken arayüzde o buton hiç yoksa, yokluğunu GORUNMEZ veya SECENEK_YOK ile kontrol et.
                - "(zorunlu)" yazan alan boşken tarayıcı formu göndermez, sunucudan mesaj gelmez.
                - Demo veriler ve sunucu mesajları Türkçe harf içermeyebilir (ör. "Uygulamasi"). Mesajın tam metnini bilmiyorsan mesaj elemanını GORUNUR ile kontrol et.
                - baslik, neden ve aciklama metinlerini kısa, sade ve doğru Türkçe yaz; ç, ğ, ı, ö, ş, ü harflerini mutlaka kullan (ör. "Kapalı hatanın önem derecesi değiştirilemez"). Kural alanına sadece numarayı yaz (ör. K9).

                # KURALLAR
                %s

                # MEVCUT TESTLER
                %s

                # SAYFA HARİTASI
                %s
                """.formatted(maxScenarios, STEP_GUIDE, rules, existingTests(), pageMap);

        JsonNode answer = gemini.ask(prompt, PLAN_SCHEMA);
        List<Gap> gaps = new ArrayList<>();
        for (JsonNode n : answer.path("eksikler")) {
            gaps.add(new Gap(text(n, "kural"), text(n, "aciklama"), text(n, "oncelik")));
        }
        List<Scenario> accepted = new ArrayList<>();
        List<Rejected> rejected = new ArrayList<>();
        readScenarios(answer, accepted, rejected);
        if (accepted.size() < maxScenarios) {
            Console.print("  Kullanilabilir senaryo: " + accepted.size() + " / " + maxScenarios + ". Yapay zekaya bir kez daha soruluyor...");
            try {
                readScenarios(gemini.ask(prompt + secondRequest(gaps, accepted, rejected), PLAN_SCHEMA), accepted, rejected);
            } catch (GeminiUnavailableException e) {
                Console.print("  Ikinci cevap alinamadi, eldeki senaryolarla devam: " + e.getMessage());
            }
        }
        Set<String> triedRules = rulesOf(accepted);
        return new Plan(gaps, accepted, rejected.stream().filter(r -> !triedRules.contains(r.rule()))
                .map(r -> r.title() + ": " + r.problem()).distinct().toList());
    }

    /** Kontrolden gecemeyen senaryo ve nedeni. */
    private record Rejected(String rule, String title, String problem, String steps) {
    }

    private String secondRequest(List<Gap> gaps, List<Scenario> accepted, List<Rejected> rejected) {
        StringBuilder text = new StringBuilder("\n# ÖNCEKİ CEVABIN\nBu soruyu az önce cevapladın ama kullanılabilir senaryo sayısı yetersiz kaldı.\n");
        text.append("Bulduğun eksikler:\n");
        gaps.forEach(g -> text.append("- ").append(g.rule()).append(" (").append(g.priority()).append("): ")
                .append(g.description()).append("\n"));
        rejected.forEach(r -> text.append("Kabul edilmeyen senaryo ").append(r.rule()).append(" \"").append(r.title())
                .append("\". Neden: ").append(r.problem()).append(". Adımları: ").append(r.steps()).append("\n"));
        if (!accepted.isEmpty()) {
            text.append("Kabul edilen kurallar, bunları tekrar yazma: ").append(String.join(", ", rulesOf(accepted))).append("\n");
        }
        return text.append("Şimdi yukarıdaki eksikler için TAM ").append(maxScenarios - accepted.size())
                .append(" senaryo yaz. Kabul edilmeyenleri düzelt ya da başka bir eksiği seç. eksikler alanını boş liste bırak.\n").toString();
    }

    private static Set<String> rulesOf(List<Scenario> scenarios) {
        Set<String> rules = new LinkedHashSet<>();
        scenarios.forEach(s -> rules.add(s.rule()));
        return rules;
    }

    /** Cevaptaki senaryolari kontrol eder; uygun olanlari accepted, digerlerini rejected listesine ekler. */
    private void readScenarios(JsonNode answer, List<Scenario> accepted, List<Rejected> rejected) {
        for (JsonNode n : answer.path("senaryolar")) {
            if (accepted.size() == maxScenarios) {
                break;
            }
            if (rulesOf(accepted).contains(text(n, "kural"))) {
                continue; // ayni kural icin ikinci senaryo
            }
            Optional<Scenario> scenario = readScenario(n);
            Optional<String> problem = scenario.isEmpty() ? Optional.of("Tanınmayan işlem var")
                    : validator.findProblem(scenario.get());
            if (problem.isPresent()) {
                rejected.add(new Rejected(text(n, "kural"), text(n, "baslik"), problem.get(), n.path("adimlar").toString()));
            } else {
                accepted.add(scenario.get());
            }
        }
    }

    /** 2. soru: senaryo kaldi; senaryo mu yanlis, uygulama mi hatali? Cevap: senaryo sirasi -> yorum. */
    Map<Integer, Evaluation> evaluate(Map<Integer, Scenario> failed, Map<Integer, RunResult> results)
            throws GeminiUnavailableException {
        StringBuilder details = new StringBuilder();
        failed.forEach((no, scenario) -> {
            RunResult result = results.get(no);
            details.append("## Senaryo ").append(no).append(" (").append(scenario.rule()).append("): ")
                    .append(scenario.title()).append("\nAdımlar: ").append(JSON.writeValueAsString(stepsToJson(scenario.steps())))
                    .append("\nKalan adım: ").append(result.failedStep()).append(" - ").append(result.message())
                    .append("\nO andaki sayfa:\n").append(result.pageState()).append("\n\n");
        });
        String prompt = """
                BugScope uygulamasında denenen aşağıdaki test senaryoları başarısız oldu. Her biri için karar ver:
                Karardan önce kosul alanına yaz: kural hangi durumda, rolde veya veriyle geçerli, sayfada gerçekte ne görünüyor?
                - SENARYO_HATALI: adım, id veya beklenen metin yanlış yazılmış ya da sayfa kuralın geçerli olduğu durumda değil (ör. kural CLOSED hata için, sayfadaki hata RESOLVED). duzeltilmisAdimlar alanına senaryonun düzeltilmiş TAM adım listesini yaz.
                - UYGULAMA_HATALI: kuralın koşulu sayfada sağlanmış ama uygulama kurala uymuyor. duzeltilmisAdimlar boş liste olsun.

                ÖNEMLİ: Kuralı değiştirme. Uygulama kurala aykırı davranıyorsa bunu doğru kabul edip senaryoyu ona uydurma.
                aciklama: ne beklendi, ne oldu, olası neden. En fazla 3 kısa ve sade Türkçe cümle.
                onem: sorun gerçekse önem derecesi önerin.

                %s

                # KURALLAR
                %s

                # BAŞARISIZ SENARYOLAR
                %s
                """.formatted(STEP_GUIDE, rules, details);

        Map<Integer, Evaluation> evaluations = new HashMap<>();
        for (JsonNode n : gemini.ask(prompt, EVALUATION_SCHEMA).path("degerlendirmeler")) {
            int no = n.path("senaryoNo").asInt(0);
            Scenario original = failed.get(no);
            if (original == null) {
                continue;
            }
            List<Step> fixed = readSteps(n.path("duzeltilmisAdimlar")).orElse(List.of());
            boolean scenarioWrong = "SENARYO_HATALI".equals(text(n, "karar"));
            boolean usable = scenarioWrong
                    && validator.findProblem(original.withSteps(fixed)).isEmpty();
            evaluations.put(no, new Evaluation(scenarioWrong, text(n, "aciklama"), text(n, "onem"), usable ? fixed : List.of()));
        }
        return evaluations;
    }

    /** Gemini'ye ulasilamazsa kullanilan, onaylanmis senaryolar. */
    static List<Scenario> readBackupScenarios(Path file) throws IOException {
        List<Scenario> scenarios = new ArrayList<>();
        for (JsonNode n : JSON.readTree(Files.readString(file, StandardCharsets.UTF_8))) {
            scenarios.add(readScenario(n).orElseThrow(
                    () -> new IllegalStateException("Yedek senaryoda tanınmayan işlem: " + text(n, "baslik"))));
        }
        return scenarios;
    }

    /** docs klasorundeki senaryo dokumanlari = projede zaten var olan testler. */
    private String existingTests() {
        StringBuilder all = new StringBuilder();
        for (String name : List.of("unit-test-senaryolari.md", "entegrasyon-test-senaryolari.md", "e2e-senaryolari.md")) {
            try {
                all.append(Files.readString(projectDir.resolve("docs").resolve(name), StandardCharsets.UTF_8)).append("\n\n");
            } catch (IOException e) {
                Console.print("Uyari: docs/" + name + " okunamadi, listeye eklenmedi.");
            }
        }
        return all.toString();
    }

    private static Optional<Scenario> readScenario(JsonNode n) {
        return readSteps(n.path("adimlar"))
                .map(steps -> new Scenario(text(n, "kural"), text(n, "baslik"), text(n, "neden"), steps));
    }

    private static Optional<List<Step>> readSteps(JsonNode array) {
        List<Step> steps = new ArrayList<>();
        for (JsonNode n : array) {
            try {
                String target = text(n, "hedef");
                steps.add(new Step(Step.Action.valueOf(text(n, "islem")),
                        target.startsWith("#") ? target.substring(1) : target, text(n, "deger")));
            } catch (IllegalArgumentException e) {
                return Optional.empty();
            }
        }
        return Optional.of(steps);
    }

    private static List<Map<String, String>> stepsToJson(List<Step> steps) {
        return steps.stream()
                .map(s -> Map.of("islem", s.action().name(), "hedef", s.target(), "deger", s.value())).toList();
    }

    private static String text(JsonNode node, String field) {
        return node.path(field).asString("");
    }
}
