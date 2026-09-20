package com.example.smartmall.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

class ModuleBoundaryTests {

    private static final String[] BUSINESS_MODULES = {
        "auth", "file", "catalog", "search", "trade", "fulfillment",
        "knowledge", "rag", "mcp", "support", "admin"
    };

    private static final String[] BUSINESS_PACKAGES = java.util.Arrays.stream(BUSINESS_MODULES)
            .map(module -> ".." + module + "..")
            .toArray(String[]::new);

    @Test
    void sharedKernelDoesNotDependOnBusinessModules() {
        ArchRule rule = noClasses()
                .that()
                .resideInAPackage("..shared..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(BUSINESS_PACKAGES);

        rule.check(new ClassFileImporter().importPackages("com.example.smartmall"));
    }

    @Test
    void sharedKernelIsFrameworkAgnostic() {
        ArchRule rule = noClasses()
                .that()
                .resideInAPackage("..shared..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(
                        "org.springframework..",
                        "jakarta.servlet..",
                        "com.baomidou..",
                        "co.elastic.clients..",
                        "org.springframework.data..",
                        "org.springframework.ai..");

        rule.check(new ClassFileImporter().importPackages("com.example.smartmall"));
    }

    @Test
    void domainDoesNotDependOnOuterLayersOrAdapters() {
        ArchRule rule = noClasses()
                .that()
                .resideInAPackage("..domain..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(
                        "..api..",
                        "..application..",
                        "..infrastructure..",
                        "..bootstrap..",
                        "org.springframework..",
                        "jakarta.servlet..",
                        "com.baomidou..",
                        "co.elastic.clients..");

        rule.allowEmptyShould(true)
                .check(new ClassFileImporter().importPackages("com.example.smartmall"));
    }

    @Test
    void apiDoesNotReachIntoInfrastructure() {
        ArchRule rule = noClasses()
                .that()
                .resideInAPackage("..api..")
                .should()
                .dependOnClassesThat()
                .resideInAPackage("..infrastructure..");

        rule.allowEmptyShould(true)
                .check(new ClassFileImporter().importPackages("com.example.smartmall"));
    }

    @Test
    void modulesOnlyReachOtherModulesThroughApplicationLayer() {
        var imported = new ClassFileImporter().importPackages("com.example.smartmall");
        for (String sourceModule : BUSINESS_MODULES) {
            String[] forbiddenTargets = java.util.Arrays.stream(BUSINESS_MODULES)
                    .filter(targetModule -> !targetModule.equals(sourceModule))
                    .flatMap(targetModule -> java.util.stream.Stream.of(
                            ".." + targetModule + ".api..",
                            ".." + targetModule + ".domain..",
                            ".." + targetModule + ".infrastructure.."))
                    .toArray(String[]::new);

            noClasses()
                    .that()
                    .resideInAPackage(".." + sourceModule + "..")
                    .should()
                    .dependOnClassesThat()
                    .resideInAnyPackage(forbiddenTargets)
                    .allowEmptyShould(true)
                    .check(imported);
        }
    }
}
