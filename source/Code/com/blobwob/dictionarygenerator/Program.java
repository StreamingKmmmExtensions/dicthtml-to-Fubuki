package com.blobwob.dictionarygenerator;





import org.xml.sax.SAXException;

import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.TransformerException;
import javax.xml.xpath.XPathExpressionException;
import java.io.File;
import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;





/**
 * This class is the program's entry point.
 *
 * @author Nate Morrison
 * @version 0.0.1
 */
public final class Program
{
    private static final int DIRECTORY_PATH_INDEX = 0;
    private static final int ERROR_EXIT_CODE = -1;
    private static final int LANGUAGE_INDEX = 2;
    private static final int NAME_INDEX = 1;
    private static final int OUTPUT_FILE_PATH_INDEX = 3;
    private static final int NUM_REQUIRED_ARGUMENTS = 4;





    private static List<File> getFilesInDirectory(final String path)
    {
        final List<File> fileList;
        final File folder;
        final File[] unprocessedFiles;


        fileList = new ArrayList<>();
        folder = new File(path);
        unprocessedFiles = folder.listFiles();


        if (unprocessedFiles == null)
        {
            throw new RuntimeException("The directory, '" + path + "' is empty or does not exist.");
        }


        for (File unprocessedFile : unprocessedFiles)
        {
            if (unprocessedFile.isFile())
            {
                fileList.addLast(unprocessedFile);
            }
        }


        Collections.sort(fileList);


        return fileList;
    }




    /**
     * Program entry point.
     * @param args Command line parameters
     * @throws ParserConfigurationException if a DocumentBuilder cannot be created which satisfies the configuration requested.
     * @throws IOException If any IO errors occur.
     * @throws SAXException If any parse errors occur.
     * @throws SQLException If a database access error occurs or the url is null
     * @throws TransformerException If an unrecoverable error occurs during the course of the transformation.
     * @throws XPathExpressionException If expression cannot be compiled.
     */
    public static void main(final String[] args)
        throws XPathExpressionException,
               ParserConfigurationException,
               IOException,
               SAXException,
               SQLException,
               TransformerException
    {
        validateArgumentCount(args.length);


        final List<File> files;
        final DictionaryBuilder builder;


        files = getFilesInDirectory(args[DIRECTORY_PATH_INDEX]);
        builder = new DictionaryBuilder(args[LANGUAGE_INDEX],
                                        args[NAME_INDEX],
                                        args[OUTPUT_FILE_PATH_INDEX]);


        for (final File file : files)
        {
            builder.addNodesFromDocument(file);
        }


        builder.buildDictionary();
    }





    private static void validateArgumentCount(final int argumentCount)
    {
        if (argumentCount != NUM_REQUIRED_ARGUMENTS)
        {
            final StringBuilder builder;

            builder = new StringBuilder();

            builder.append("Invalid number of arguments. Got ");
            builder.append(argumentCount);
            builder.append(". Expected ");
            builder.append(NUM_REQUIRED_ARGUMENTS);
            builder.append(".");

            System.out.println(builder.toString());
            System.exit(ERROR_EXIT_CODE);
        }
    }
}
