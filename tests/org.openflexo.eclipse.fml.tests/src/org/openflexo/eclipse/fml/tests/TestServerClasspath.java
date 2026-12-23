package org.openflexo.eclipse.fml.tests;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.Test;
import org.openflexo.eclipse.fml.ServerClasspath;
import org.openflexo.eclipse.fml.ServerClasspath.Distribution;
import org.openflexo.eclipse.fml.ServerClasspath.Jar;

/** The jars of the server and of the adapters put together, as the VS Code extension does (test/classpath.test.js) */
public class TestServerClasspath {

	private static Distribution distribution(String name, String openflexo, String heap, List<String> options, String... coordinates) {
		List<Jar> jars = Arrays.stream(coordinates).map(c -> new Jar(Path.of(name, c.replace(':', '-') + ".jar"), c))
				.collect(Collectors.toList());
		return new Distribution(name, "1", openflexo, heap, null, options, jars, Path.of(name));
	}

	private static final Distribution SERVER = distribution("server", "3.0", null, List.of("-Xmx512m", "-Dx=y"), "o:lsp:3.0",
			"org.slf4j:slf4j-api:2.0.20");

	private static List<String> coordinates(ServerClasspath classpath) {
		return classpath.jars().stream().map(Jar::coordinates).collect(Collectors.toList());
	}

	@Test
	public void versions() {
		assertTrue(ServerClasspath.compareVersions("2.0.20", "2.0.17") > 0);
		assertTrue(ServerClasspath.compareVersions("2.0.9", "2.0.17") < 0);
		assertTrue(ServerClasspath.compareVersions("1.2", "1.2.1") < 0);
		assertTrue(ServerClasspath.compareVersions("1.2-SNAPSHOT", "1.2") < 0);
		assertEquals(0, ServerClasspath.compareVersions("1.0.0.Final", "1.0.0"));
		assertEquals(0, ServerClasspath.compareVersions("1.2-RC1", "1.2-rc1"));
	}

	@Test
	public void aModuleIsThereOnce() {
		ServerClasspath classpath = new ServerClasspath(SERVER,
				List.of(distribution("a", "3.0", null, List.of(), "o:a:3.0", "g:lib:2.0.17", "org.slf4j:slf4j-api:2.0.21"),
						distribution("b", "3.0", null, List.of(), "g:lib:2.0.18", "o:b:3.0"),
						distribution("c", "3.0", null, List.of(), "g:lib:2.0.9")));
		assertEquals(List.of("o:lsp:3.0", "org.slf4j:slf4j-api:2.0.20", "o:a:3.0", "g:lib:2.0.18", "o:b:3.0"), coordinates(classpath));
		assertEquals(3, classpath.warnings().size());
	}

	@Test
	public void sameVersionsAreNotWorthAWarning() {
		ServerClasspath classpath = new ServerClasspath(SERVER, List.of(distribution("a", "3.0", null, List.of(), "g:lib:1"),
				distribution("b", "3.0", null, List.of(), "g:lib:1")));
		assertEquals(3, classpath.jars().size());
		assertEquals(List.of(), classpath.warnings());
	}

	@Test
	public void anotherOpenflexoVersionGivesAWarning() {
		assertEquals(1, new ServerClasspath(SERVER, List.of(distribution("a", "3.1", null, List.of(), "o:a:3.1"))).warnings().size());
	}

	@Test
	public void theHeapIsTheLargestAdvised() {
		assertEquals(List.of("-Dx=y", "-Xmx1024m"), new ServerClasspath(SERVER,
				List.of(distribution("a", "3.0", "1g", List.of()), distribution("b", "3.0", "768m", List.of()))).jvmOptions());
		assertEquals(SERVER.jvmOptions(),
				new ServerClasspath(SERVER, List.of(distribution("a", "3.0", "256m", List.of()))).jvmOptions());
	}
}
