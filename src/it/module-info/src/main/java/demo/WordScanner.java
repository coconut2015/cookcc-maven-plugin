/*
 * WordScanner test input.
 */
package demo;

import org.yuanheng.cookcc.CookCCOption;
import org.yuanheng.cookcc.Lex;

/**
 * A grammar in a module.
 */
@CookCCOption
public class WordScanner extends WordLexer
{
	public int words;

	@Lex (pattern = "[a-z]+")
	protected void word ()
	{
		++words;
	}

	@Lex (pattern = "(.|\\n)")
	protected void ignore ()
	{
	}

	@Lex (pattern = "<<EOF>>")
	protected int eof ()
	{
		return 0;
	}
}
