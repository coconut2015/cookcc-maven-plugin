String log = new File (basedir, 'build.log').getText ('UTF-8')

// CookCC printed or reported the grammar error.
assert log.contains ('Unexpected end of input') : 'the grammar error is missing'

// Maven kept running after the error and reported the failed step.  When
// CookCC called System.exit (), the build stopped without these lines.
assert log.contains ('BUILD FAILURE') : 'Maven did not report BUILD FAILURE'
assert log.contains ('CookCC failed on src/main/xcc/bad.xcc') : 'the plugin did not report the failed file'
return true
