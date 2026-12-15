String log = new File (basedir, 'build.log').getText ('UTF-8')

assert log.contains ('CookCC version 0.3.3 is too old.  The plugin needs CookCC 0.4.0 or later.') : 'the version check did not report the old version'
assert log.contains ('BUILD FAILURE') : 'Maven did not report BUILD FAILURE'
return true
