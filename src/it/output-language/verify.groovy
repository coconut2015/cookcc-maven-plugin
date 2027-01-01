// Another output language: no output directory of the Java output is added.
String yacc = new File (basedir, 'target/words.y').getText ('UTF-8')
assert yacc.contains ('%start words') : 'not a yacc grammar'

// The -d option of a task is used instead of the source directory.
assert new File (basedir, 'generated/demo/Own.java').isFile ()
assert !new File (basedir, 'src/main/java/demo/Own.java').exists () : 'the -d option was ignored'

// The source directory is still the default, also with -lang java.
assert new File (basedir, 'src/main/java/demo/Words.java').isFile ()
assert !new File (basedir, 'generated/demo/Words.java').exists ()
assert new File (basedir, 'target/classes/demo/Words.class').isFile ()
return true
