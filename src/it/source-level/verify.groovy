// The plugin logs the javac command that runs the annotation processor.
String log = new File (basedir, 'build.log').getText ('UTF-8')
String javac = log.readLines ().find { it.startsWith ('[DEBUG] javac ') }
assert javac != null : 'javac command not logged'
assert javac.contains (' -source 8 ') : javac
assert javac.contains (' -target 8 ') : javac

// The lexer was generated.
assert new File (basedir, 'src/main/java/demo/WordLexer.java').getText ('UTF-8').contains ('yyLex')
return true
