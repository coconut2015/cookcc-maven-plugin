/*
 * WordScanner test input.
 */
package demo;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.mutable.MutableInt;

import org.yuanheng.cookcc.CookCCOption;
import org.yuanheng.cookcc.Lex;
import org.yuanheng.cookcc.Lexs;

/**
 * Counts the words and the upper case words in its input.  The imports come
 * from the commons-lang3 dependency, so CookCC's javac run needs the
 * project's class path.
 */
@CookCCOption
public class WordScanner extends WordLexer
{
	final MutableInt words = new MutableInt ();
	final MutableInt upperWords = new MutableInt ();

	@Lex (pattern = "[a-zA-Z]+")
	protected void word ()
	{
		words.increment ();
		if (StringUtils.isAllUpperCase (yyText ()))
		{
			upperWords.increment ();
		}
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
