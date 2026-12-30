package com.liveauction;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;

/** Each package directly under com.liveauction is a module. Its "internal" package is private. */
class ModuleRulesTest {

	private static final String ROOT = "com.liveauction.";

	private final JavaClasses classes = new ClassFileImporter()
		.withImportOption(new ImportOption.DoNotIncludeTests())
		.importPackages("com.liveauction");

	@Test
	void noModuleUsesTheInternalsOfAnother() {
		var modules = classes.stream()
			.map(type -> type.getPackageName())
			.filter(name -> name.startsWith(ROOT))
			.map(name -> name.substring(ROOT.length()).split("\\.")[0])
			.collect(Collectors.toSet());
		assertThat(modules).contains("auction", "bidding", "user");

		for (var module : modules) {
			noClasses().that()
				.resideOutsideOfPackage(ROOT + module + "..")
				.should()
				.dependOnClassesThat()
				.resideInAPackage(ROOT + module + ".internal..")
				.allowEmptyShould(true)
				.check(classes);
		}
	}

	@Test
	void modulesDoNotDependOnEachOtherInACircle() {
		slices().matching(ROOT + "(*)..").should().beFreeOfCycles().check(classes);
	}

}
