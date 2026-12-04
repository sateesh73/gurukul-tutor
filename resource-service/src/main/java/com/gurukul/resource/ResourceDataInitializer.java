package com.gurukul.resource;

import com.gurukul.dto.SubscriptionPackage;
import com.gurukul.dto.ToolType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
class ResourceDataInitializer implements CommandLineRunner {

    private final ResourceToolRepository repository;

    @Override
    public void run(String... args) {
        if (repository.findByCompanyIdAndToolTypeOrderByCreatedAtDesc(1L, ToolType.NOTES).isEmpty()) {
            ResourceTool notesTool = ResourceTool.builder()
                    .companyId(1L)
                    .title("Gurukul Study Notes")
                    .description("Rich Markdown & live-preview study notes workspace for teachers and students.")
                    .toolType(ToolType.NOTES)
                    .productCode("NOTES")
                    .subscriptionPackage(SubscriptionPackage.SILVER)
                    .targetAudience("ALL")
                    .price(new BigDecimal("15.00"))
                    .sellable(true)
                    .payload(Map.of(
                            "content",
                            "<h2>Welcome to Gurukul Notes</h2><p>Use this workspace to organize lecture notes, formulas, and revision guides.</p><ul><li>Rich live formatting &amp; Markdown source mode</li><li>Available for both teachers and students</li></ul>"
                    ))
                    .createdBy("system")
                    .createdAt(Instant.now())
                    .updatedAt(Instant.now())
                    .build();
            repository.save(notesTool);
            log.info("Registered default NOTES tool in resourcedb for companyId=1");
        }
        if (repository.findByCompanyIdAndToolTypeOrderByCreatedAtDesc(1L, ToolType.ATTENDANCE_SHEET).isEmpty()) {
            ResourceTool attendanceTool = ResourceTool.builder()
                    .companyId(1L)
                    .title("Gurukul Attendance & Calendar")
                    .description("Online & offline class attendance register, monthly marks report, and Notion-style calendar linked to notes.")
                    .toolType(ToolType.ATTENDANCE_SHEET)
                    .productCode("ATTENDANCE_SHEET")
                    .subscriptionPackage(SubscriptionPackage.SILVER)
                    .targetAudience("ALL")
                    .price(new BigDecimal("19.00"))
                    .sellable(true)
                    .payload(Map.of("modes", List.of("ONLINE", "OFFLINE"), "calendarEnabled", true))
                    .createdBy("system")
                    .createdAt(Instant.now())
                    .updatedAt(Instant.now())
                    .build();
            repository.save(attendanceTool);
            log.info("Registered default ATTENDANCE_SHEET tool in resourcedb for companyId=1");
        }
    }
}
