/*
 * WordScanner test input.
 */
package demo;

import org.yuanheng.cookcc.CookCCOption;
import org.yuanheng.cookcc.Lex;
import org.yuanheng.cookcc.Lexs;

/**
 * Counts the words in its input.  CookCC generates the lexer tables into the
 * parent class, WordLexer.
 */
@CookCCOption
public class WordScanner extends WordLexer
{
	int words;

	@Lex (pattern = "[a-zA-Z]+")
	protected void word ()
	{
		++words;
	}

	@Lexs (patterns = {
		@Lex (pattern = "[^a-zA-Z]"),
		@Lex (pattern = "\\n")
	})
	protected void ignore ()
	{
	}

	@Lex (pattern = "<<EOF>>")
	protected int eof ()
	{
		return 0;
	}
}
