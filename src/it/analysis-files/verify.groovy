// The annotation grammar's lexer analysis and the .xcc grammar's parser
// analysis are in the build directory.
assert new File (basedir, 'target/cookcc_lexer_analysis.txt').isFile () : 'lexer analysis not in target'
assert new File (basedir, 'target/cookcc_parser_analysis.txt').isFile () : 'parser analysis not in target'

// Not in the class output directory, nor where Maven was started.
assert !new File (basedir, 'target/classes/cookcc_lexer_analysis.txt').exists () : 'lexer analysis in target/classes'
assert !new File (basedir, 'cookcc_lexer_analysis.txt').exists () : 'lexer analysis in the project directory'
assert !new File (basedir, 'cookcc_parser_analysis.txt').exists () : 'parser analysis in the project directory'

// So the jar has no analysis file.
File jar = new File (basedir, 'target/analysis-files-1.0.jar')
assert jar.isFile ()
java.util.zip.ZipFile zip = new java.util.zip.ZipFile (jar)
try
{
	assert zip.getEntry ('cookcc_lexer_analysis.txt') == null : 'lexer analysis in the jar'
	assert zip.getEntry ('demo/SumParser.class') != null : 'SumParser was not compiled'
}
finally
{
	zip.close ()
}
return true
