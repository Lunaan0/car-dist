package com.ruoyi.extend.config;

import com.ruoyi.extend.service.AppStaticAssetsMigrationService;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

import java.nio.file.Path;

/** 仅在显式传入 --app-static-assets-migrate 时运行，普通 Web 启动完全不受影响。 */
@Component
public class AppStaticAssetsMigrationRunner implements ApplicationRunner {
    private final AppStaticAssetsMigrationService service;
    private final ConfigurableApplicationContext context;

    public AppStaticAssetsMigrationRunner(AppStaticAssetsMigrationService service, ConfigurableApplicationContext context) {
        this.service = service;
        this.context = context;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!args.containsOption("app-static-assets-migrate")) return;
        int exitCode = 0;
        try {
            String source = option(args, "source-dir", null);
            if (source == null) throw new IllegalArgumentException("必须指定 --source-dir");
            Path output = Path.of(option(args, "output-dir", "tmp/app-static-migration"));
            int retry = Integer.parseInt(option(args, "retry", "3"));
            boolean execute = args.containsOption("execute");
            boolean overwrite = args.containsOption("overwrite");
            var summary = service.migrate(Path.of(source), output, execute, overwrite, retry);
            System.out.printf("App static migration finished: total=%d uploaded=%d skipped=%d failed=%d conflicts=%d%n",
                    summary.total, summary.uploaded, summary.skipped, summary.failed, summary.conflicts);
            if (summary.hasFailures()) exitCode = 1;
        } catch (Exception exception) {
            System.err.println("App static migration failed: " + exception.getMessage());
            exitCode = 2;
        }
        int finalExitCode = exitCode;
        int springExitCode = SpringApplication.exit(context, () -> finalExitCode);
        System.exit(springExitCode == 0 ? finalExitCode : springExitCode);
    }

    private String option(ApplicationArguments args, String name, String fallback) {
        return args.containsOption(name) && !args.getOptionValues(name).isEmpty()
                ? args.getOptionValues(name).get(0) : fallback;
    }
}
