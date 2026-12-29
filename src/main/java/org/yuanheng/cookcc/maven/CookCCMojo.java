/*
 * Copyright (c) 2017-2026 Heng Yuan
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.yuanheng.cookcc.maven;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;

import org.apache.maven.artifact.Artifact;
import org.apache.maven.artifact.DependencyResolutionRequiredException;
import org.apache.maven.artifact.versioning.ComparableVersion;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugin.logging.Log;
import org.apache.maven.plugins.annotations.Component;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.apache.maven.project.MavenProject;
import org.codehaus.plexus.compiler.Compiler;
import org.codehaus.plexus.compiler.CompilerConfiguration;
import org.codehaus.plexus.compiler.manager.CompilerManager;
import org.codehaus.plexus.compiler.manager.NoSuchCompilerException;
import org.codehaus.plexus.configuration.PlexusConfiguration;

/**
 * @author	Heng Yuan
 */
// The CookCC jar and the classes that annotated grammars import come from the
// project's dependencies, so Maven must resolve them (compile scope includes
// provided) before the goal runs.
@Mojo (name = "run", requiresDependencyResolution = ResolutionScope.COMPILE)
public class CookCCMojo extends AbstractMojo
{
	public final static String PROCESSOR = "org.yuanheng.cookcc.input.ap.CookCCProcessor";

	/** The oldest CookCC version that the plugin works with. */
	private final static String MINIMUM_COOKCC_VERSION = "0.4.0";

	/** The Java level for annotation grammars when neither the plugin nor the project sets one. */
	private final static String DEFAULT_JAVA_LEVEL = "1.8";

	/**
	 * Plexus compiler manager.
	 */
	@Component
	private CompilerManager compilerManager;
	@Parameter (property = "maven.compiler.compilerId", defaultValue = "javac")
	private String compilerId;
	@Parameter (property = "maven.compiler.compilerVersion")
	private String compilerVersion;

	/**
	 * The Java source level for annotation grammars.  Without it, the
	 * project's maven.compiler.release, then maven.compiler.source, then 1.8.
	 */
	@Parameter (property = "source")
	private String source;

	/**
	 * The Java target level for annotation grammars.  Without it, the
	 * project's maven.compiler.release, then maven.compiler.target, then 1.8.
	 */
	@Parameter (property = "target")
	private String target;

	/**
	 * The encoding of annotation grammars.  Without it, the project's
	 * project.build.sourceEncoding, then the platform's default encoding.
	 */
	@Parameter (property = "encoding", defaultValue = "${project.build.sourceEncoding}")
	private String encoding;

	@Parameter (defaultValue = "${maven.compiler.release}", readonly = true)
	private String compilerRelease;

	@Parameter (defaultValue = "${maven.compiler.source}", readonly = true)
	private String compilerSource;

	@Parameter (defaultValue = "${maven.compiler.target}", readonly = true)
	private String compilerTarget;

	@Parameter (property = "verbose")
	private boolean verbose;

	@Parameter
	private PlexusConfiguration tasks;

	@Parameter (defaultValue = "${project}", readonly = true, required = true)
	private MavenProject m_project;

	private CompilerConfiguration createBaseCompilerConfig (String cookccPath) throws MojoExecutionException
	{
		CompilerConfiguration config = new CompilerConfiguration ();
		
		String classDir = m_project.getBuild ().getOutputDirectory ();

		// javac -d option
		config.setOutputLocation (classDir);
		// recent plexus-compiler versions fail with a NullPointerException without it
		config.setBuildDirectory (new File (m_project.getBuild ().getDirectory ()));
		// source and target versions: the same as the project's, unless set for the plugin
		config.setSourceVersion (getJavaLevel (source, compilerSource));
		config.setTargetVersion (getJavaLevel (target, compilerTarget));
		// javac -encoding option.  A wrong encoding is not an error for javac: the
		// lexer would just not match the characters of the patterns.
		if (isSet (encoding))
		{
			config.setSourceEncoding (encoding);
		}
		// disable warining of bootstrap class path not set in conjunction with -source
		config.addCompilerCustomArgument ("-Xlint:-options", null);
		// When a type is found both in the source path and in the class output
		// directory, read the source.  CookCC copies the file header and class
		// javadoc from the source of the generated parent class.  javac's default,
		// -Xprefer:newer, picks the class file after any earlier build, which loses
		// both headers unless "mvn clean" was run first.
		config.addCompilerCustomArgument ("-Xprefer:source", null);
		// Run javac in the build directory, where CookCC writes its analysis
		// files.  They used to land in the class output directory, and so in
		// the jar.
		File buildDir = new File (m_project.getBuild ().getDirectory ());
		if (!buildDir.isDirectory () && !buildDir.mkdirs ())
		{
			throw new MojoExecutionException ("Unable to create " + buildDir);
		}
		config.setWorkingDirectory (buildDir);

		// annotation processing only
		config.setProc ("only");
		// set the annotation process to CookCC
		config.setAnnotationProcessors (new String[]{ PROCESSOR });
		// The class path: the CookCC jar, the class output directory and the
		// project's compile class path, so that an annotated grammar can import
		// classes from the project's dependencies.  javac reports unresolved
		// imports even with -proc:only, which fails the task.
		Set<String> classpath = new LinkedHashSet<String> ();
		classpath.add (cookccPath);
		classpath.add (classDir);
		try
		{
			classpath.addAll (m_project.getCompileClasspathElements ());
		}
		catch (DependencyResolutionRequiredException ex)
		{
			throw new MojoExecutionException ("Unable to get the compile class path.", ex);
		}
		for (String entry : classpath)
		{
			config.addClasspathEntry (entry);
		}
		// Also add the source directories: the main one first, then the ones that
		// other plugins added before, such as for generated sources.  A grammar can
		// import classes from any of them.
		String src = getJavaSrcDir ();
		Set<String> sourceDirs = new LinkedHashSet<String> ();
		sourceDirs.add (src);
		for (String root : m_project.getCompileSourceRoots ())
		{
			sourceDirs.add (resolve (root).getPath ());
		}
		for (String sourceDir : sourceDirs)
		{
			config.addSourceLocation (sourceDir);
		}
		// set the CookCC output directory to be the java source directory, the
		// same directory that the .xcc tasks write to.
		config.addCompilerCustomArgument ("-Ad=" + src, null);

		if (hasModuleInfo (config))
		{
			// javac takes the grammar as a part of the project's module if it finds
			// module-info in the source path or in the output directory, and then
			// looks for the required modules in the module path, not in the class
			// path.  Only the annotation processor runs here, so leave the module
			// out: source files are found in the class path too.
			for (String location : config.getSourceLocations ())
			{
				config.addClasspathEntry (location);
			}
			config.setSourceLocations (new ArrayList<String> ());
			// nothing is written there with -proc:only
			config.setOutputLocation (buildDir.getPath ());
		}

		// always forking
		config.setFork (true);
		config.setVerbose (verbose);
		return config;
	}

	/**
	 * Checks if the project is a Java module.
	 *
	 * @param   config
	 *          the compiler configuration with the source directories.
	 * @return  true if one of the source directories has a module-info.java.
	 */
	private static boolean hasModuleInfo (CompilerConfiguration config)
	{
		for (String location : config.getSourceLocations ())
		{
			if (new File (location, "module-info.java").isFile ())
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * Gets the Java source or target level for annotation grammars.
	 *
	 * @param   value           the level set for the plugin, or null.
	 * @param   projectValue    the project's maven.compiler.source or
	 *                          maven.compiler.target, or null.
	 * @return  the level: the plugin's, else the project's
	 *          maven.compiler.release, else projectValue, else 1.8.
	 */
	String getJavaLevel (String value, String projectValue)
	{
		if (isSet (value))
		{
			return value;
		}
		if (isSet (compilerRelease))
		{
			return compilerRelease;
		}
		if (isSet (projectValue))
		{
			return projectValue;
		}
		return DEFAULT_JAVA_LEVEL;
	}

	private static boolean isSet (String value)
	{
		return value != null && value.trim ().length () > 0;
	}

	/**
	 * Gets the directory that CookCC writes the generated Java files to: the
	 * project's main source directory (${project.build.sourceDirectory}, by
	 * default src/main/java).  Both the .xcc tasks and the annotation grammar
	 * tasks use it, so all generated files end up in the same place, no matter
	 * which other source roots (such as generated-sources ones) the project has.
	 *
	 * @return	the absolute path of the main source directory.
	 * @throws	MojoExecutionException
	 *			if the project has no source directory.
	 */
	public String getJavaSrcDir () throws MojoExecutionException
	{
		String src = m_project.getBuild ().getSourceDirectory ();
		if (src == null)
		{
			throw new MojoExecutionException ("Unable to locate Java source directory.");
		}
		return resolve (src).getPath ();
	}

	/**
	 * Resolves a path against the project's base directory, the directory of
	 * its pom.xml, instead of the working directory of the JVM, which is
	 * different in "mvn -f sub/pom.xml" and in reactor builds started from the
	 * parent project.
	 *
	 * @param	path
	 *			an absolute path, or a path relative to the project's base
	 *			directory.
	 * @return	the absolute file.
	 */
	File resolve (String path)
	{
		File file = new File (path);
		if (!file.isAbsolute ())
		{
			file = new File (m_project.getBasedir (), path);
		}
		return file;
	}

	public void execute () throws MojoExecutionException, MojoFailureException
	{
		// Get the compiler
		Compiler compiler;
		try
		{
			compiler = compilerManager.getCompiler (compilerId);
		}
		catch (NoSuchCompilerException ex)
		{
			throw new MojoExecutionException ("no compiler found", ex);
		}

		// Find the CookCC jar among the resolved dependencies.
		Artifact artifact = null;
		for (Artifact a : m_project.getArtifacts ())
		{
			if ("cookcc".equals (a.getArtifactId ()) && "org.yuanheng.cookcc".equals (a.getGroupId ()))
			{
				artifact = a;
				break;
			}
		}
		if (artifact == null)
		{
			throw new MojoExecutionException ("No cookcc dependency found.");
		}
		if (new ComparableVersion (artifact.getBaseVersion ()).compareTo (new ComparableVersion (MINIMUM_COOKCC_VERSION)) < 0)
		{
			throw new MojoExecutionException ("CookCC version " + artifact.getBaseVersion () + " is too old.  The plugin needs CookCC " + MINIMUM_COOKCC_VERSION + " or later.");
		}
		File cookccJar = artifact.getFile ();
		String cookccPath = null;
		if (cookccJar != null && cookccJar.isFile ())
		{
			try
			{
				cookccPath = cookccJar.getCanonicalPath ();
			}
			catch (IOException ex)
			{
			}
		}
		if (cookccPath == null)
		{
			throw new MojoExecutionException ("Unable to locate CookCC jar.");
		}

		if (tasks == null || tasks.getChildCount () == 0)
		{
			throw new MojoExecutionException ("No CookCC tasks.");
		}

		PlexusConfiguration[] children = tasks.getChildren ();
		Log log = getLog ();
		for (PlexusConfiguration child : children)
		{
			if (!"task".equals (child.getName ()))
			{
				continue;
			}
			Task t = TaskFactory.getTask (child, this);
			t.execute (log, compiler, createBaseCompilerConfig (cookccPath), getJavaSrcDir (), cookccPath);
		}

	}
}
