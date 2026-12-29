/*
 * WordScanner test input.
 */
package demo;

import demo.other.Counter;

import org.yuanheng.cookcc.CookCCOption;
import org.yuanheng.cookcc.Lex;

/**
 * Uses a class from src/generated/java.
 */
@CookCCOption
public class WordScanner extends WordLexer
{
	public int words;

	@Lex (pattern = "[a-z]+")
	protected void word ()
	{
		words = Counter.next (words);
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
