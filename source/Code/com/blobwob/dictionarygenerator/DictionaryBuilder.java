package com.blobwob.dictionarygenerator;





import org.w3c.dom.Document;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.*;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import javax.xml.xpath.*;
import java.io.File;
import java.io.IOException;
import java.io.StringWriter;
import java.sql.*;
import java.util.*;





/**
 * This class builds HTML dictionaries with a SQLite backend.
 *
 * @author Nate Morrison
 * @version 0.0.1
 */
public class DictionaryBuilder
{
    private static final String CREATE_ENTRY_TABLE_STATEMENT = "CREATE TABLE \"Entry\" (\"ID\" INTEGER NOT NULL DEFAULT 0 UNIQUE, \"XML\" TEXT NOT NULL,PRIMARY KEY(\"ID\" AUTOINCREMENT));";
    private static final String CREATE_IDX_WORDS_STATEMENT = "CREATE UNIQUE INDEX \"IDX_Words\" ON \"Word\" (\"Name\"	ASC);";
    private static final String CREATE_WORD_TABLE_STATEMENT = "CREATE TABLE \"Word\" (\"ID\" INTEGER NOT NULL UNIQUE,\"Name\" TEXT NOT NULL UNIQUE,PRIMARY KEY(\"ID\" AUTOINCREMENT));";
    private static final String CREATE_WORD_ENTRIES_TABLE_STATEMENT = "CREATE TABLE \"WordEntries\" (\"WordID\" INTEGER NOT NULL,\"EntryID\" INTEGER NOT NULL,\"ItemOrder\" INTEGER NOT NULL DEFAULT -1,\"Alias\" INTEGER NOT NULL DEFAULT 0,FOREIGN KEY(\"EntryID\") REFERENCES \"Entry\"(\"ID\"),FOREIGN KEY(\"WordID\") REFERENCES \"Word\"(\"ID\"));";
    private static final String INSERT_ALIAS_STATEMENT = "INSERT INTO \"WordEntries\" (\"WordID\", \"EntryID\", \"ItemOrder\", \"Alias\") VALUES (?, ?, ?, ?);";
    private static final String INSERT_ENTRY_STATEMENT = "INSERT INTO \"Entry\" (\"XML\") VALUES (?);";
    private static final String INSERT_WORD_STATEMENT = "INSERT INTO \"Word\" (\"Name\") VALUES (?);";
    private static final String SELECT_ORDER_STATEMENT = "SELECT MAX(\"ItemOrder\") AS \"GreatestItemOrder\" FROM \"WordEntries\" WHERE \"WordID\" = ?;";
    private static final String SELECT_WORD_ID_QUERY = "SELECT \"ID\" FROM \"Word\" WHERE \"Name\" = ?;";

    private static final int ALIAS_INDEX = 4;
    private static final int DEFAULT_WORD_ORDER = -1;
    private static final int ENTRY_ID_INDEX = 2;
    private static final String FILE_EXTENSION = ".db";
    private static final int FIRST_ALIAS_INDEX = 0;
    private static final int ORDER_INDEX = 3;
    private static final int PRIMARY_KEY_INDEX = 1;
    private static final int ROOT_WORD_INDEX = 0;
    private static final int SQL_FALSE = 0;
    private static final int SQL_TRUE = 1;
    private static final int WORD_ID_INDEX = 1;
    private static final int WORD_INDEX = 1;
    private static final int XML_INDEX = 1;

    private final Connection connection;
    private final Set<String> wordSet;
    private final String language;
    private final String name;
    private final List<Node> nodeList;
    private final PreparedStatement selectWordIDStatement;
    private final PreparedStatement insertAliasStatement;
    private final PreparedStatement insertXmlStatement;
    private final XPathExpression selectAliasesExpression;
    private final XPathExpression selectNameExpression;
    private final PreparedStatement selectOrderStatement;
    private final XPathFactory xPathFactory;




    /**
     * Constructor
     *
     * @param language Native name of the language(s) in which the dictionary's contents are in; cannot be null.
     * @param name     Name of the dictionary - this will be used when generating SQLite databases; cannot be null.
     * @param outputPath Path of the new file; cannot be null.
     * @throws SQLException If a database access error occurs or the url is null
     * @throws XPathExpressionException If expression cannot be compiled.
     */
    public DictionaryBuilder(final String language,
                             final String name,
                             final String outputPath)
        throws SQLException, XPathExpressionException
    {
        final String connectionUri;


        if (language == null)
        {
            throw new NullPointerException("Invalid language: null");
        }

        if (name == null)
        {
            throw new NullPointerException("Invalid name: null");
        }


        connectionUri = "jdbc:sqlite:" + outputPath + FILE_EXTENSION;
        connection = DriverManager.getConnection(connectionUri);


        createDatabase(connection);
        connection.setAutoCommit(false);


        wordSet = new HashSet<>();
        insertAliasStatement = connection.prepareStatement(INSERT_ALIAS_STATEMENT);
        insertXmlStatement = connection.prepareStatement(INSERT_ENTRY_STATEMENT);
        this.language = language;
        this.name = name;
        nodeList = new ArrayList<>();
        selectOrderStatement = connection.prepareStatement(SELECT_ORDER_STATEMENT);
        selectWordIDStatement = connection.prepareStatement("SELECT \"ID\" FROM \"Word\" WHERE \"Name\" = ?;");
        xPathFactory = XPathFactory.newInstance();


        final XPath xpath = xPathFactory.newXPath();

        selectAliasesExpression = xpath.compile("var/variant");
        selectNameExpression = xpath.compile("p/a/@name");
    }




    /**
     * Append an XML node to the dictionary.
     *
     * @param node Node to be added; cannot be null.
     */
    public final void addNode(final Node node)
    {
        nodeList.addLast(node);
    }




    /**
     * Add words to the dictionary from an XML document.
     *
     * @param file XML file; cannot be null.
     * @throws ParserConfigurationException if a DocumentBuilder cannot be created which satisfies the configuration requested.
     * @throws IOException                  If any IO errors occur.
     * @throws SAXException                 If any parse errors occur.
     * @throws XPathExpressionException     If expression cannot be compiled.
     */
    public final void addNodesFromDocument(final File file)
        throws ParserConfigurationException, IOException, SAXException, XPathExpressionException
    {
        final DocumentBuilderFactory documentFactory;
        final DocumentBuilder builder;
        final Document document;

        documentFactory = DocumentBuilderFactory.newInstance();

        documentFactory.setNamespaceAware(false);
        documentFactory.setIgnoringElementContentWhitespace(false);
        documentFactory.setCoalescing(false);
        documentFactory.setExpandEntityReferences(true);

        builder = documentFactory.newDocumentBuilder();
        document = builder.parse(file);


        final XPathExpression expression;
        final NodeList nodes;
        final XPath xPath;

        xPath = xPathFactory.newXPath();
        expression = xPath.compile("//w");
        nodes = (NodeList) expression.evaluate(document,
                                               XPathConstants.NODESET);


        for (int i = 0;
             i < nodes.getLength();
             i++)
        {
            addNode(nodes.item(i));
        }
    }




    /**
     * Generate the dictionary file.
     *
     * @throws SQLException If a database access error occurs or the url is null
     * @throws TransformerException If an unrecoverable error occurs during the course of the transformation.
     * @throws XPathExpressionException If expression cannot be compiled.
     */
    public void buildDictionary()
        throws SQLException,
               TransformerException,
               XPathExpressionException
    {
        // Get all dictionary words and aliases in the dictionary in a format that can be used
        // for later operations.
        final List<List<Word>> words;

        words = new ArrayList<>();

        System.out.println(java.time.LocalDateTime.now());
        System.out.println("Adding nodes to list...");

        for (final Node node : nodeList)
        {
            words.addLast(getNodeWords(node));
        }

        System.out.println("Added nodes to list.");
        System.out.println(java.time.LocalDateTime.now());



        final PreparedStatement insertWordStatement;

        insertWordStatement = connection.prepareStatement(INSERT_WORD_STATEMENT);

        // Insert all words into the database.
        System.out.println("Number of nodes: " + nodeList.size());
        System.out.println("Number of words: " + words.size());
        System.out.println("Inserting words...");


        for (final String wordName : wordSet)
        {
            if (wordName.equals("reagan, ronald") ||
                wordName.equals("reagan") ||
                wordName.equals("ronald reagan"))
            {
                System.out.println("Regan found.");
            }

            insertWordStatement.setString(WORD_INDEX, wordName);
            insertWordStatement.execute();
        }


        connection.commit();
        System.out.println("Inserted all words.");
        System.out.println("Index size: " + wordSet.size());
        System.out.println(java.time.LocalDateTime.now());
        System.out.println("Inserting XML...");

        // Add nodes to the database and create relations.
        for (final List<Word> wordList : words)
        {
            // Deal with name
            final long entryID;
            final ResultSet resultSet;


            insertXmlStatement.setString(XML_INDEX, wordList.getFirst().getXml());
            insertXmlStatement.execute();

            resultSet = insertXmlStatement.getGeneratedKeys();

            if (resultSet.next())
            {
                entryID = resultSet.getLong(PRIMARY_KEY_INDEX);
            }
            else
            {
                throw new SQLException("A primary key was not generated for the word, \"" +
                                       wordList.getFirst().getName() +
                                       "\".");
            }


            // Aliases
            for (final Word word : wordList)
            {
                final long aliasID;
                final String name;


                name = word.getName();


                try
                {
                    aliasID = getWordID(name);
                }
                catch (SQLException exception)
                {
                    System.out.println("An ID for the word, \"" +
                                           name +
                                           "\" could not be found."
                    );

                    throw exception;
                }

                if (name.equals("reagan, ronald") ||
                    name.equals("reagan") ||
                    name.equals("ronald reagan"))
                {
                    System.out.println("Regan found. ID: " + aliasID);
                }

                insertAliasStatement.setLong(WORD_INDEX, aliasID);
                insertAliasStatement.setLong(ENTRY_ID_INDEX, entryID);
                insertAliasStatement.setLong(ALIAS_INDEX, word.isAliasSQL());


                // Insert WordEntries row
                final ResultSet orderResults;

                long order;


                selectOrderStatement.setLong(WORD_ID_INDEX, aliasID);

                orderResults = selectOrderStatement.executeQuery();

                if (orderResults.next())
                {
                    order = orderResults.getLong("GreatestItemOrder");
                }
                else
                {
                    order = DEFAULT_WORD_ORDER;
                }


                if (word.isAlias())
                {
                    insertAliasStatement.setLong(ORDER_INDEX, DEFAULT_WORD_ORDER);
                }
                else
                {
                    order++;

                    insertAliasStatement.setLong(ORDER_INDEX, order);
                }

                insertAliasStatement.execute();
                insertAliasStatement.clearParameters();
            }
        }


        System.out.println("Inserted XML.");
        System.out.println(java.time.LocalDateTime.now());
        connection.commit();
        connection.close();
    }





    private static void createDatabase(final Connection connection)
        throws SQLException
    {
        final Statement statement;

        statement = connection.createStatement();

        statement.execute(CREATE_ENTRY_TABLE_STATEMENT);
        statement.execute(CREATE_WORD_TABLE_STATEMENT);
        statement.execute(CREATE_WORD_ENTRIES_TABLE_STATEMENT);
        statement.execute(CREATE_IDX_WORDS_STATEMENT);
    }




    /**
     * @return Native name of the language(s) in which the dictionary's contents are in.
     */
    public final String getLanguage()
    {
        return language;
    }




    /**
     * @return Name of the dictionary
     */
    public final String getName()
    {
        return name;
    }





    private List<Word> getNodeWords(final Node node)
        throws XPathExpressionException, TransformerException
    {
        final NodeList aliasNodeList;
        final List<Word> nameList;
        final String wordName;
        final Word word;
        final String wordXML;


        aliasNodeList = (NodeList) selectAliasesExpression.evaluate(node, XPathConstants.NODESET);
        nameList = new ArrayList<>();
        wordName = ((String) selectNameExpression.evaluate(node, XPathConstants.STRING)).toLowerCase(Locale.ROOT);
        wordXML = removeVarNode(node);
        word = new Word(wordName, false, wordXML);


        nameList.addFirst(word);
        wordSet.add(wordName);



        // We're getting aliases here.
        for (int i = FIRST_ALIAS_INDEX;
             i < aliasNodeList.getLength();
             i++)
        {
            final NamedNodeMap attributes;
            final String aliasName;
            final Word alias;

            attributes = aliasNodeList.item(i).getAttributes();
            aliasName = attributes.getNamedItem("name")
                                  .getNodeValue()
                                  .toLowerCase(Locale.ROOT);
            alias = new Word(aliasName, true, null);

            nameList.addLast(alias);
            wordSet.add(aliasName);
        }


        return nameList;
    }




    /**
     * @return Get the list of XML nodes.
     */
    public final List<Node> getNodeList()
    {
        return nodeList;
    }





    private long getWordID(final String word)
        throws SQLException
    {
        final ResultSet result;

        selectWordIDStatement.setString(WORD_INDEX, word);

        result = selectWordIDStatement.executeQuery();

        return result.getLong("ID");
    }




    /**
     * Convert an XML node to a textual representation.
     *
     * @param node XML node to be converted; cannot be null.
     * @return Textual representation of the XML node.
     * @throws TransformerConfigurationException If an unrecoverable error occurs during the course of the transformation.
     */
    public static String nodeToText(final Node node)
        throws TransformerException
    {
        final TransformerFactory transformerFactory;
        final Transformer transformer;
        final DOMSource source;


        transformerFactory = TransformerFactory.newInstance();
        transformer = transformerFactory.newTransformer();
        source = new DOMSource(node);

        transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION,
                                      "yes");
        transformer.setOutputProperty(OutputKeys.INDENT,
                                      "yes");


        final StringWriter writer;
        final StreamResult result;

        writer = new StringWriter();
        result = new StreamResult(writer);

        transformer.transform(source,
                              result);


        return writer.toString();
    }





    private String removeVarNode(final Node node)
        throws XPathExpressionException,
               TransformerException
    {
        final XPathExpression expression;
        final Node newNode;
        final XPath xPath;


        xPath = xPathFactory.newXPath();
        expression = xPath.compile("var");
        newNode = ((Node) expression.evaluate(node, XPathConstants.NODE));

        if (newNode != null)
        {
            node.removeChild(newNode);
        }


        final DOMSource domSource;
        final Transformer transformer;
        final TransformerFactory transformerFactory;


        transformerFactory = TransformerFactory.newInstance();
        transformer = transformerFactory.newTransformer();
        domSource = new DOMSource(node);

        transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION,
                                      "yes");
        transformer.setOutputProperty(OutputKeys.INDENT,
                                      "yes");


        final StringWriter writer;
        final StreamResult result;

        writer = new StringWriter();
        result = new StreamResult(writer);

        transformer.transform(domSource, result);


        return writer.toString();
    }
}
