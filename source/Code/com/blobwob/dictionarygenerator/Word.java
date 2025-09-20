package com.blobwob.dictionarygenerator;





/**
 * This class is a simple representation of a word for the purposes of this application.
 *
 * @author Nate Morrison
 * @version 0.0.1
 */
public class Word
{
    private static final int SQL_FALSE = 0;
    private static final int SQL_TRUE = 1;


    private final String word;
    private final boolean alias;
    private final String xml;




    /**
     * Constructor
     * @param word Name of the word; cannot be null.
     * @param alias True if the word is an alias, otherwise false.
     * @param xml Deserialised XML data representing the definition of the word.
     */
    public Word(final String word,
                final boolean alias,
                final String xml)
    {
        if (word == null)
        {
            throw new NullPointerException("Invalid word: null");
        }
        else
        {
            this.word = word;
        }

        this.alias = alias;
        this.xml = xml;
    }




    /**
     * @return Name of the word
     */
    public final String getName()
    {
        return word;
    }




    /**
     * Get the XML form of the word.
     * @return Deserialised XML data representing the definition of the word.
     */
    public final String getXml()
    {
        return xml;
    }




    /**
     * @return True if the word is an alias, otherwise false.
     */
    public final boolean isAlias()
    {
        return alias;
    }




    /**
     *
     * @return True if the word is an alias, otherwise false.
     */
    public final long isAliasSQL()
    {
        if (alias)
        {
            return SQL_TRUE;
        }
        else
        {
            return SQL_FALSE;
        }
    }
}
