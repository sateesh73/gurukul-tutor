package com.gurukul.sandbox;

import com.gurukul.security.CorrelationIdFilter;
import jakarta.validation.constraints.NotBlank;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class CourseSandboxService {

    public record CodeLanguageDto(int languageId, String key, String name, String template) {}
    public record CodeRunRequest(String language, Integer languageId,
                                 @NotBlank(message = "Source code is required") String sourceCode,
                                 String stdin, String expectedOutput) {}
    public record CodeRunResultDto(String status, String stdout, String stderr, String compileOutput,
                                   String timeSeconds, Integer memoryKb, Boolean passed) {}

    private static final List<CodeLanguageDto> LANGUAGES = List.of(
            new CodeLanguageDto(62, "java", "Java (OpenJDK)",
                    "public class Main {\n    public static void main(String[] args) {\n        System.out.println(\"Hello Gurukul!\");\n    }\n}"),
            new CodeLanguageDto(71, "python", "Python 3",
                    "print(\"Hello Gurukul!\")"),
            new CodeLanguageDto(54, "cpp", "C++ (GCC)",
                    "#include <iostream>\nint main() {\n    std::cout << \"Hello Gurukul!\" << std::endl;\n    return 0;\n}"),
            new CodeLanguageDto(63, "javascript", "JavaScript (Node.js)",
                    "console.log(\"Hello Gurukul!\");")
    );

    private final RestClient restClient;
    private final boolean enabled;
    private final CircuitBreakerFactory<?, ?> circuitBreakerFactory;

    @Autowired
    public CourseSandboxService(
            @Value("${app.judge0.enabled:false}") boolean enabled,
            @Value("${app.judge0.base-url:http://localhost:2358}") String baseUrl,
            @Autowired(required = false) CircuitBreakerFactory<?, ?> circuitBreakerFactory) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(8));
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(new org.springframework.http.client.BufferingClientHttpRequestFactory(factory))
                .build();
        this.enabled = enabled;
        this.circuitBreakerFactory = circuitBreakerFactory;
    }

    public List<CodeLanguageDto> listLanguages() {
        return LANGUAGES;
    }

    public CodeRunResultDto runCode(CodeRunRequest req) {
        int langId = resolveLanguageId(req.language(), req.languageId());
        if (!enabled) {
            return new CodeRunResultDto(
                    "SANDBOX_DISABLED",
                    "",
                    "Judge0 sandbox is disabled (start infra with --profile sandbox and set JUDGE0_ENABLED=true).",
                    "",
                    null,
                    null,
                    null);
        }
        java.util.function.Supplier<CodeRunResultDto> call = () -> executeSubmission(langId, req);
        if (circuitBreakerFactory == null) {
            try {
                return call.get();
            } catch (Exception ex) {
                log.warn("[corrId={}] COURSE_JUDGE0_UNAVAILABLE reason={}",
                        MDC.get(CorrelationIdFilter.MDC_KEY), ex.getMessage());
                return unavailableResult(ex.getMessage());
            }
        }
        return circuitBreakerFactory.create("judge0").run(
                call::get,
                throwable -> {
                    log.warn("[corrId={}] COURSE_JUDGE0_FALLBACK reason={}",
                            MDC.get(CorrelationIdFilter.MDC_KEY), throwable.getMessage());
                    return unavailableResult(throwable.getMessage());
                }
        );
    }

    @SuppressWarnings("unchecked")
    private CodeRunResultDto executeSubmission(int langId, CodeRunRequest req) {
        Map<String, Object> resp = restClient.post()
                .uri("/submissions?base64_encoded=false&wait=true")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "language_id", langId,
                        "source_code", req.sourceCode(),
                        "stdin", req.stdin() != null ? req.stdin() : "",
                        "memory_limit", 4096000,
                        "enable_per_process_and_thread_time_limit", true,
                        "enable_per_process_and_thread_memory_limit", true
                ))
                .retrieve()
                .body(Map.class);
        if (resp == null) {
            return unavailableResult("Empty Judge0 response");
        }
        String status = resp.get("status") instanceof Map<?, ?> s ? String.valueOf(s.get("description")) : "UNKNOWN";
        String stdout = resp.get("stdout") != null ? String.valueOf(resp.get("stdout")) : "";
        String stderr = resp.get("stderr") != null ? String.valueOf(resp.get("stderr")) : "";
        String compileOutput = resp.get("compile_output") != null ? String.valueOf(resp.get("compile_output")) : "";
        String time = resp.get("time") != null ? String.valueOf(resp.get("time")) : null;
        Integer memory = resp.get("memory") instanceof Number n ? n.intValue() : null;
        Boolean passed = StringUtils.hasText(req.expectedOutput())
                ? req.expectedOutput().trim().equals(stdout.trim())
                : null;
        return new CodeRunResultDto(status, stdout, stderr, compileOutput, time, memory, passed);
    }

    private int resolveLanguageId(String key, Integer explicitId) {
        if (explicitId != null && explicitId > 0) return explicitId;
        if (StringUtils.hasText(key)) {
            return LANGUAGES.stream()
                    .filter(l -> l.key().equalsIgnoreCase(key.trim()))
                    .mapToInt(CodeLanguageDto::languageId)
                    .findFirst()
                    .orElse(62);
        }
        return 62;
    }

    private CodeRunResultDto unavailableResult(String reason) {
        return new CodeRunResultDto("SANDBOX_UNAVAILABLE", "", "Code sandbox unavailable: " + reason, "", null, null, null);
    }
}
