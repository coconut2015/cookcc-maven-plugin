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
import org.codehaus.plexus.configuration.PlexusConfiguration;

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
		for (Option option : m_options)
		{
			arguments.add ("-" + option.opt);
			if (option.arg != null)
			{
				arguments.add (option.arg);
			}
		}

		arguments.add ("-d");
		arguments.add (javaSrcDir);

		arguments.add (m_src);
		String[] args = arguments.toArray (new String[arguments.size ()]);

		String msg = "java -jar " + cookccPath;
		for (String arg : arguments)
		{
			msg += " " + arg;
		}
		log.debug (msg);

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
		runInSeparateJvm (cookccPath, arguments);
	}

	/**
	 * Runs CookCC's command line in a new JVM, using the JVM that runs Maven.  CookCC prints its
	 * warnings and errors to this process's output.
	 *
	 * @param	cookccPath
	 *			the CookCC jar.
	 * @param	arguments
	 *			the command line arguments.
	 * @throws	MojoExecutionException
	 *			if the JVM cannot be started.
	 * @throws	MojoFailureException
	 *			if CookCC exits with an error.
	 */
	private void runInSeparateJvm (String cookccPath, List<String> arguments)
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
			Process process = new ProcessBuilder (command).inheritIO ().start ();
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

	private static boolean getBoolean (PlexusConfiguration xml, String attr)
	{
		if ("true".equals (xml.getAttribute (attr)))
			return true;
		return false;
	}

	public static XccTask getTask (PlexusConfiguration taskXml) throws MojoExecutionException
	{
		String src = taskXml.getAttribute ("src");
		if (src == null)
		{
			throw new MojoExecutionException ("Missing src attribute.");
		}

		String str;
		ArrayList<Option> options = new ArrayList<Option> ();

		if (getBoolean (taskXml, "debug"))
			options.add (new Option ("-Adebug", null));

		if (getBoolean (taskXml, "defaultReduce"))
			options.add (new Option ("-Adefaultreduce", null));

		if (getBoolean (taskXml, "lexerAnalysis"))
			options.add (new Option ("-Alexeranalysis", null));

		if (getBoolean (taskXml, "analysis"))
			options.add (new Option ("-Aanalysis", null));

		if ((str = taskXml.getAttribute ("lexerTable")) != null)
			options.add (new Option ("-Alexertable", str));
		if ((str = taskXml.getAttribute ("parserTable")) != null)
			options.add (new Option ("-Aparsertable", str));

		if (src.endsWith (".java"))
		{
			// deal with java specific options here
			if (getBoolean (taskXml, "public"))
				options.add (new Option ("-Apublic", null));
			if (getBoolean (taskXml, "abstract"))
				options.add (new Option ("-Aabstract", null));
			if ((str = taskXml.getAttribute ("extend")) != null)
				options.add (new Option ("-Aextend=" + str, null));
		}

		if (taskXml.getChildCount () > 0)
		{
			for (PlexusConfiguration optionXml : taskXml.getChildren ())
			{
				if (!"option".equals (optionXml.getName ()))
					throw new MojoExecutionException ("Unknown tag: " + optionXml.getName ());
				String name = optionXml.getAttribute ("name");
				if (name == null)
					throw new MojoExecutionException ("<option> tag missing name attribute.");
				if (!name.startsWith ("-"))
					throw new MojoExecutionException ("Invalid option: " + name);
				String value = optionXml.getAttribute ("value");
				options.add (new Option ("-A" + name.substring (1) + "=" + value, null));
			}
		}

		return new XccTask (src, options.toArray (new Option[options.size ()]));
	}
}
