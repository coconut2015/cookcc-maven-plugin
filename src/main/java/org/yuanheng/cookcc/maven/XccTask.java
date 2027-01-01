/*
 * Copyright (c) 2017-2027 Heng Yuan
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
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.List;

import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugin.logging.Log;
import org.codehaus.plexus.compiler.Compiler;
import org.codehaus.plexus.compiler.CompilerConfiguration;

/**
 * This task run cookcc directly.  The most common use is to compile .xcc files.
 *
 * @author	Heng Yuan
 */
class XccTask implements Task
{
	private String m_src;
	private Option[] m_options;

	XccTask (String src, Option[] options)
	{
		m_src = src;
		m_options = options;
	}

	public void execute (Log log, Compiler compiler, CompilerConfiguration config, String javaSrcDir, String cookccPath) throws MojoExecutionException, MojoFailureException
	{
		File file = new File (m_src);
		if (!file.isFile ())
		{
			throw new MojoExecutionException ("File " + m_src + " does not exist.");
		}

		// Build arguments
		ArrayList<String> arguments = new ArrayList<String> ();
		String lang = "java";
		boolean hasDirectory = false;
		for (Option option : m_options)
		{
			if ("lang".equals (option.opt))
			{
				lang = option.arg;
			}
			else if ("d".equals (option.opt))
			{
				hasDirectory = true;
			}
			arguments.add ("-" + option.opt);
			if (option.arg != null)
			{
				arguments.add (option.arg);
			}
		}

		// -d is an option of the Java output only, and the last one wins
		if ("java".equals (lang) && !hasDirectory)
		{
			arguments.add ("-d");
			arguments.add (javaSrcDir);
		}

		// the build directory, where the analysis files go
		File buildDir = config.getWorkingDirectory ();

		// Load the jar
		File cookccJar = new File (cookccPath);
		if (!cookccJar.exists ())
		{
			throw new MojoExecutionException ("Failed to load " + cookccPath);
		}
		URLClassLoader cl = null;
		try
		{
			cl = new URLClassLoader (new URL[]{ cookccJar.toURI ().toURL () });
			Class<?> c = cl.loadClass ("org.yuanheng.cookcc.Main");
			// CookCC runs in Maven's JVM, whose working directory can be anywhere, so name the
			// directory of the analysis files if this CookCC version has the option for it
			String analysisDirOption = getAnalysisDirOption (c);
			if (analysisDirOption != null && buildDir != null)
			{
				arguments.add (0, buildDir.getPath ());
				arguments.add (0, analysisDirOption);
			}
			arguments.add (m_src);
			String[] args = arguments.toArray (new String[arguments.size ()]);
			logCommand (log, cookccPath, arguments);

			Method run;
			try
			{
				run = c.getMethod ("run", String[].class);
			}
			catch (NoSuchMethodException ex)
			{
				run = null;
			}
			if (run != null)
			{
				run.invoke (null, new Object[]{ args });
				return;
			}
		}
		catch (InvocationTargetException ex)
		{
			// an error in the grammar or the options: fail the build, not the plugin
			Throwable cause = ex.getCause ();
			String error = cause.getMessage ();
			if (error == null)
			{
				error = cause.toString ();
			}
			throw new MojoFailureException ("CookCC failed on " + m_src + ": " + error, cause);
		}
		catch (Exception ex)
		{
			throw new MojoExecutionException ("Error executing CookCC", ex);
		}
		finally
		{
			if (cl != null)
			{
				try
				{
					cl.close ();
				}
				catch (IOException ex)
				{
				}
			}
		}

		// CookCC before 1.0 only has main (), which calls System.exit () on an error and would end
		// Maven's JVM with it, so run it in a JVM of its own
		log.debug ("CookCC has no Main.run (); running it in a separate JVM.");
		runInSeparateJvm (cookccPath, arguments, buildDir);
	}

	private static void logCommand (Log log, String cookccPath, List<String> arguments)
	{
		String msg = "java -jar " + cookccPath;
		for (String arg : arguments)
		{
			msg += " " + arg;
		}
		log.debug (msg);
	}

	/**
	 * Gets the option that sets the directory of the analysis files.
	 *
	 * @param   main    CookCC's Main class.
	 * @return  the option, or null if this CookCC version doesn't have it.
	 */
	private static String getAnalysisDirOption (Class<?> main)
	{
		try
		{
			return (String)main.getField ("OPTION_ANALYSIS_DIR").get (null);
		}
		catch (Exception ex)
		{
			return null;
		}
	}

	/**
	 * Runs CookCC's command line in a new JVM, using the JVM that runs Maven.  CookCC prints its
	 * warnings and errors to this process's output.
	 *
	 * @param	cookccPath
	 *			the CookCC jar.
	 * @param	arguments
	 *			the command line arguments.
	 * @param	workingDir
	 *			the working directory, where CookCC writes the analysis files,
	 *			or null for the current one.
	 * @throws	MojoExecutionException
	 *			if the JVM cannot be started.
	 * @throws	MojoFailureException
	 *			if CookCC exits with an error.
	 */
	private void runInSeparateJvm (String cookccPath, List<String> arguments, File workingDir)
		throws MojoExecutionException, MojoFailureException
	{
		String java = System.getProperty ("java.home") + File.separator + "bin" + File.separator +
			"java";
		if (File.separatorChar == '\\')
		{
			java += ".exe";
		}
		List<String> command = new ArrayList<String> ();
		command.add (java);
		command.add ("-cp");
		command.add (cookccPath);
		command.add ("org.yuanheng.cookcc.Main");
		command.addAll (arguments);

		int exitCode;
		try
		{
			Process process = new ProcessBuilder (command).directory (workingDir).inheritIO ().start ();
			exitCode = process.waitFor ();
		}
		catch (IOException ex)
		{
			throw new MojoExecutionException ("Unable to run " + java, ex);
		}
		catch (InterruptedException ex)
		{
			Thread.currentThread ().interrupt ();
			throw new MojoExecutionException ("Interrupted while running CookCC", ex);
		}
		if (exitCode != 0)
		{
			throw new MojoFailureException ("CookCC failed on " + m_src + " (exit code " + exitCode +
				"); see the error above.");
		}
	}
}
