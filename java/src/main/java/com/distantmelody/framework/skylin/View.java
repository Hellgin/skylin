package com.distantmelody.framework.skylin;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Blob;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.distantmelody.library.json.J;
import com.distantmelody.framework.skylin.bridge.SkylinBridgeVirtualMethods;
import com.distantmelody.framework.skylin.server.SkylinConnection;
import com.distantmelody.framework.skylin.util.SqlUtil;

public class View implements SkylinBridgeVirtualMethods
{
	private static final Logger LOG = LoggerFactory.getLogger(View.class);

	private String query;
	private String registeredQuery;
	protected Class rowType = null;
	//private Class rowAccessType;
	protected ArrayList<ViewRow> rows = new ArrayList<ViewRow>();
	String columnNames[] = {};
	String columnSqlNames[];
	Class columnTypes[] = {};
	//public Class[] lovs;
	//public String[][]extraMappingOverides;
	protected boolean columnEditable[] = null;
	protected String[] keyFields = {};	
	//CM cm;
	public AM am;
	protected int currentRowIndex = -1;
	private String currentCol;
	
	public static Class number = BigDecimal.class;
	public static Class date = Timestamp.class;
	public static Class string = String.class;
	
	protected ArrayList<String> bindingNames = new ArrayList<String>();
	private ArrayList<Object> bindingValues = new ArrayList<Object>();
	private ArrayList<Class> bindingTypes = new ArrayList<Class>();
	private String[] setKeyLater;
	protected Class setRowTypeLater;
	private String[] setEditableColumnsLater;
	boolean reverseEditableColumnsLater;
	
	private ArrayList<String> checkBoxes = new ArrayList<String>();
	private ArrayList<String> yes = new ArrayList<String>();
	private ArrayList<String> no = new ArrayList<String>();
	
	boolean autoValidateAllLovs = true;
	private String filterSql;
	private ArrayList filterSqlvalues;
	private boolean initialized;
	
	private String name;
	
	int nextRowLinkId = 1;
	int linkId;
	
	private boolean readOnly;
	
	public ViewRow owner;
	
	public ArrayList<String> defaultLinkCol;
	public ArrayList<String> defaultLinkBindVar;
	//public ArrayList<Class> defaultLinkBindVarType;
	
	public ArrayList<Class> defaultChildLinkClass;
	public ArrayList<String> defaultChildLinkClassInstanceName;
	boolean freeColumns ;
	private boolean isSelectable = true;
	
	private String sortOnCol;
	private String sortDir;
	
	private String[] sortableCols;

	private static final SecureRandom TOKENS = new SecureRandom();
	private final Map<String, FileUploadGrant> fileUploadGrants = new HashMap<String, FileUploadGrant>();
	
	//private static ConcurrentHashMap<Class,ViewGenCache> genCache = new ConcurrentHashMap<Class,ViewGenCache>();
	//private boolean noGenCache = false;
	
	public View(AM am)
	{
		this.am = am;
		if (am.nextName != null)
		{
			name = am.nextName;
			am.nextName = null;
		}
		else
		{
			name = getClass().getSimpleName();
		}
		if (!am.initialized)
		{
			am.addView(this);
		}
	}
	
	/**
	 * Connection that probes and runs this view. A view whose table is on another pool overrides this.
	 */
	protected Connection queryConnection()
	{
		return am.getNewConnection();
	}

	public void executeQuery()
	{
		Connection con = null;
		try
		{
			con = queryConnection();
			executeQuery(con);
		}
		finally
		{
			SqlUtil.safeClose(null,null,con);
		}
	}
	
	public void executeQuery(Connection con)
	{
		if (query == null)return;
		if (!initialized && am.views.contains(this))
		{
			throw new SkylinException(getAM(),"View " + getClass().getSimpleName() + " is not yet initialized");
		}
		clear();
		if (query != null)
		{
					String registeredQuery = this.registeredQuery;
					if (filterSql != null)
					{
						registeredQuery = "select * from ("+registeredQuery+") filter_sub where 1 = 1 " + filterSql;
					}
					PreparedStatement stmt = null;
					ResultSet rs = null;
				    try 
				    {
				    	//System.out.println(registeredQuery);
				    	//Connection con = am.getNewConnection();
				        stmt = con.prepareStatement(registeredQuery);
				        am.setCurrentStatement(stmt);
				        for (int i = 0; i < bindingNames.size();i++)
				        {
				        	Class type = bindingTypes.get(i);
				        	Object value = bindingValues.get(i);
				        	//if (type == null)
				        	{
				        		//throw new SkylinException(getAM(),"Bind varuable " + bindingNames.get(i) + " does not have its type set in view object " + getClass().getSimpleName());
				        		
				        	}
				        	if (value instanceof PostgresArray array)
				        	{
				        		stmt.setArray(i+1, con.createArrayOf(array.elementType(), array.elements()));
				        	}
				        	else if (value != null)
				        	{
				        		stmt.setObject(i+1, value);
				        	}
				        	else //There must be a way to determine the sqlType from the given java type...
				        	{
				        		
				        		if (type == number)
				        		{
				        			stmt.setNull(i+1, Types.NUMERIC);
				        		}
				        		else if (type == string)
				        		{
				        			stmt.setNull(i+1, Types.VARCHAR);
				        		}
				        		else if (type == date)
				        		{
				        			stmt.setNull(i+1, Types.DATE);
				        		}
				        		else if (type == java.sql.Array.class)
				        		{
				        			stmt.setNull(i+1, Types.ARRAY);
				        		}
				        		else
				        		{
				        			stmt.setNull(i+1, Types.VARCHAR);
				        			//throw new SkylinException(getAM(),"Unsuported Bind var type: " + bindingTypes.get(i).getName());//not realy unsuported... just wont work with null values, see above comment
				        		}
				        		//stmt.setNull(i+1, Types.VARCHAR);
				        	}
				        }
				        if (filterSqlvalues != null)
				        {
					        for (int i = 0; i < filterSqlvalues.size();i++)
					        {
					        	stmt.setObject(i+1+bindingNames.size(), filterSqlvalues.get(i));
					        }
				        }
				        rs = stmt.executeQuery();
				       // ArrayList<Integer> newBlobColumnIndex = new ArrayList<Integer>();
				        while (rs.next()) 
				        {
				        	//newBlobColumnIndex.clear();
				        	Class r = rowType;
				        	if (r == null)
				        	{
				        		r = ViewRow.class;
				        	}
				        	ViewRow row = (ViewRow) r.getDeclaredConstructor(View.class).newInstance(this);
				        	for (int i = 0; i < columnNames.length;i++)
				        	{
				        		if (columnTypes[i] == java.sql.Timestamp.class)
				        		{
				        			Object date = rs.getObject(i+1);
				        			if (date != null)
				        			{
				        				// newer JDBC drivers hand out java.time values for DATE / DATETIME columns; keep the wall clock time
				        				if (date instanceof java.time.LocalDateTime)
				        				{
				        					date = Timestamp.valueOf((java.time.LocalDateTime) date);
				        				}
				        				else if (date instanceof java.time.LocalDate)
				        				{
				        					date = Timestamp.valueOf(((java.time.LocalDate) date).atStartOfDay());
				        				}
				        				else if (date instanceof java.sql.Date)
				        				{
				        					date = new Timestamp(((java.sql.Date) date).getTime());
				        				}
				        			}
				        			row.values.put(columnNames[i],date);
				        		}
				        		else if (columnTypes[i] == SkylinBlob.class)
				        		{
				        			ByteArrayOutputStream b = new ByteArrayOutputStream();
				        		    InputStream in = rs.getBinaryStream(i+1);
				        		    SkylinBlob sb = (SkylinBlob)row.getValueInternal(columnNames[i]);
				        		    if (in != null)
				        		    {
					        		    byte[] buffer = new byte[16384];
					        		    int len;
					        		    while ((len = in.read(buffer)) != -1) 
					        		    {
					        		    	b.write(buffer, 0, len);
					        		    }
					        		    sb.data = b.toByteArray();
				        		    }
				        		    sb.session = am.session;
				
				        		    //row.values[i] = sb;
				        		    row.values.put(columnNames[i],sb);
				        		    b.close();
				        		}
				        		else if (columnTypes[i] == BigDecimal.class)
				        		{
				        			Object v = rs.getObject(i+1);
				        			if (v != null)
				        			{
				        				if (v instanceof java.math.BigInteger)
				        				{
				        					v = new BigDecimal((java.math.BigInteger)v);
				        				}
				        				else if (v instanceof Number && !(v instanceof BigDecimal))
				        				{
				        					v = new BigDecimal(v.toString());
				        				}
				        			}
				        			row.values.put(columnNames[i],v);
				        		}
				        		else
				        		{
				        			//row.values[i] = rs.getObject(i+1);
				        			 row.values.put(columnNames[i],rs.getObject(i+1));
				        		}
				        	}
				        	/*
				        	for (int i = 0; i < newBlobColumnIndex.size();i++)
				        	{
				        		am.addBlobPointer(this,row.getKey(),newBlobColumnIndex.get(i));
				        	}
				        	*/
				        }
				    }
				    catch (SQLException e ) 
				    {
				        String what = "SQL error in view " + getClass().getSimpleName();
				        getAM().fatal(getAM().logDatabaseError(what, e));
				        throw new SkylinException(what, e);
				    } 
				    catch (Exception e)
				    {
				    	e.printStackTrace();
				    }
				    finally 
				    {
				        	try 
					        {
						        rs.close();    
							} 
					        catch (Exception e) 
					        {
	
							} 
				        	try 
				        	{
								stmt.close();
							} 
				        	catch (Exception e) {

							}
				        
				    }
				
		}
	}
	
	public ViewRow getCurrentRow()
	{
		if (currentRowIndex == -1 || currentRowIndex >= rows.size())
		{
			return null;
		}
		return rows.get(currentRowIndex); 
	}
	
	public Object getCurrentRowN()
	{
		Object ret = getCurrentRow();
		if (ret == null);ret = new NullViewRow();
		return ret;
	}
	
	public int getCurrentRowIndex()
	{
		return currentRowIndex;
	}
	
	public Object getCurrentRowKey()
	{
		if (getCurrentRow() != null)
		{
			return getCurrentRow().getKey();
		}
		return null;
	}
	
	public ViewRow getRowAtIndex(int i)
	{
		return rows.get(i); 
	}
	
	public void setKey(String... keyColumns)
	{
		if (freeColumns)
		{
			throw new SkylinException(getAM(),"setKey not yet supported in free columns mode");
		}
		if (columnNames.length == 0)
		{
			setKeyLater = keyColumns;
			return;
		}
		keyFields = new String[keyColumns.length];
		loop:
		for (int i = 0; i < keyFields.length;i++)
		{
			for (int j = 0; j < columnNames.length;j++)
			{
				if (columnNames[j].equals(keyColumns[i]))
				{
					keyFields[i] = keyColumns[i];
					continue loop;
				}
			}
			throw new SkylinException(getAM(),"CANNOT SET KEY: Field " + keyColumns[i] + " does not exist in view " + getClass().getSimpleName());
		}
	}
	
	public void setLov(String columnName, Class lovClass, String... extraMappingOverides)
	{
		if (defaultChildLinkClass == null)
		{
			defaultChildLinkClass = new ArrayList<Class>();
			defaultChildLinkClassInstanceName = new ArrayList<String>();
		}
		defaultChildLinkClass.add(lovClass);
		defaultChildLinkClassInstanceName.add(columnName+"_lov");
		
	}

	public int getSize() {
		return rows.size();
	}
	
    public int indexOf(Object rowKey) {
        if (rowKey == null)
        {
        	return -1;
        }
        for (int i = 0; i < rows.size();i++)
        {
            if (rowKey.equals(rows.get(i).getKey())) 
            {
                return i;
            }
        }
        return -1;
    }


	public void setCurrentRow(int i) 
	{
		currentRowIndex = i;
	}

	public void init()
	{
		
	}
	
	public void genColumns()
	{
		if (rowType == null && setRowTypeLater == null)
		{
			setRowType(ViewRow.class);
		}
		if (query == null ||columnNames.length > 0 || columnTypes.length > 0)
		{
			return;
		}
		// The probe query only needs the result metadata, so every bind variable becomes null. "limit null" and
		// "offset null" are syntax errors in MySQL/PostgreSQL, so the paging clauses get a harmless number instead.
		String probe = registeredQuery
				.replaceAll("(?i)\\blimit\\s+\\?", "limit 1")
				.replaceAll("(?i)\\boffset\\s+\\?", "offset 0")
				.replace("?", "null");
		String q = "select * from ("+probe+") col_gen_sub where 1 = 2";
		ResultSet t = null;
		Connection con = null;
		PreparedStatement stmt = null;
		if (registeredQuery != null)
		{
			//ViewGenCache cacheForThisClass = genCache.get(getClass());
			//if (cacheForThisClass == null || noGenCache)
			{
				try
				{
		
						con = queryConnection();
						stmt = con.prepareStatement(q);
						am.setCurrentStatement(stmt);
						t = stmt.executeQuery();
						int count = t.getMetaData().getColumnCount();
						columnNames = new String[count];
						columnTypes = new Class[count];
						for (int i = 0; i < count; i++)
						{
						
							columnTypes[i] = Class.forName(t.getMetaData().getColumnClassName(i+1));
							if (columnTypes[i] == java.sql.Date.class || columnTypes[i] == java.time.LocalDateTime.class
								|| columnTypes[i] == java.time.LocalDate.class)
							{
								columnTypes[i] = java.sql.Timestamp.class;
							}
							else if (Blob.class.isAssignableFrom(columnTypes[i]) ||columnTypes[i] == byte[].class)
							{
								columnTypes[i] = SkylinBlob.class;
							}
							else if (columnTypes[i] == Integer.class)
							{
								columnTypes[i] = BigDecimal.class;
							}
							else if (columnTypes[i] == Double.class)
							{
								columnTypes[i] = BigDecimal.class;
							}
							else if (columnTypes[i] == Long.class || columnTypes[i] == Short.class || columnTypes[i] == Float.class || columnTypes[i] == java.math.BigInteger.class)
							{
								columnTypes[i] = BigDecimal.class;
							}
							String name = t.getMetaData().getColumnName(i+1).toLowerCase();
							name = camelType(name);	
							columnNames[i] = name;
							
							if (!validAttributeName(name))
							{
								throw new SkylinException(getAM(),"Cannot generate a attribute for column " + name + " in view object " + getClass().getSimpleName() + ". Use an alias to simplify the column name or take out illiegal characters");
							}
						}
					}
					catch (Exception e)
					{
						e.printStackTrace();
						throw new SkylinException(getAM(),"Error generating columns in View " + getClass().getSimpleName());	
					}
					finally
					{
						SqlUtil.safeClose(t,stmt,con);
					}
					ViewGenCache c = new ViewGenCache();
					c.columnNames = columnNames;
					c.columnTypes = columnTypes;
					//genCache.put(getClass(), c);
				}
			/*
				else
				{
					columnNames = cacheForThisClass.columnNames;
					columnTypes = cacheForThisClass.columnTypes;
				}*/
			}
			if (setKeyLater != null)
			{
				setKey(setKeyLater);
				setKeyLater = null;
			}
			if (setEditableColumnsLater != null)
			{
				if (reverseEditableColumnsLater)
				{
					setNotEditableColumns(setEditableColumnsLater);
				}
				else
				{
					setEditableColumns(setEditableColumnsLater);
				}
				setEditableColumnsLater = null;
			}
			if (rowType == null)
			{
				setRowType(setRowTypeLater);
			}
			setRowTypeLater = null;

		


		
		
	}

	private boolean validAttributeName(String name) 
	{
		name = name.toLowerCase();
		String legal = "abcdefghijklmnopqrstuvwxyz1234567890_";
		for (int i = 0; i < name.length();i++)
		{
			if (!legal.contains(name.charAt(i)+""))
			{
				return false;
			}
		}
		return true;
	}

	private String camelType(String name) 
	{
		name = name.toLowerCase();
		for (int c = 0; c < name.length();c++)
		{
			if (name.charAt(c) == '_')
			{
				name = name.replaceFirst("_", "");
				name = name.substring(0,c) + (name.charAt(c)+"").toUpperCase() +name.substring(c+1,name.length());
			}
		}
		return name;
	}

	public void clear() 
	{
		rows.clear();
		if (currentRowIndex != -1)
		{
			setCurrentRow(-1);
		}
	}
	
	public void setQuery(String q)
	{
		bindingNames.clear();
		bindingValues.clear();
		bindingTypes.clear();
		query = q;
		boolean inText = false;
		for (int c = 0; c < q.length();c++)
		{
			if (q.charAt(c) == '\'')
			{
				inText = !inText;
				continue;
			}
			if (inText)
			{
				continue;
			}
			if (q.charAt(c) == ':')
			{
				int i = c+1;
				loop:
				for (; i < q.length();i++)
				{
					if (" ),|\n\r\t".contains(q.charAt(i)+""))
					{
						break loop;
					}				
				}
				String binding = q.substring(c+1, i);
				
				bindingNames.add(camelType(binding));
				bindingValues.add(null);
				bindingTypes.add(null);
				
				q = q.replaceFirst(":"+binding, "?");
			}
		}
		registeredQuery = q;
	}
	
	public String getQuery()
	{
		return query;
	}
	
	//@Deprecated
	public void setBindVar(String name,Class type, Object value)
	{
		boolean found = false;
		for (int i = 0; i < bindingNames.size();i++)
		{
			if (bindingNames.get(i).equals(name))
			{
				bindingTypes.set(i, type);
				bindingValues.set(i, value);
				found = true;
			}
		}
		if (!found)
		{
			throw new SkylinException(getAM(),"No bind var named " + name + " exists in view object " + getClass().getSimpleName());
		}
	}

	/**
	 * Binds an array, by the database type of {@code con} (or of the AM's datasource when {@code con} is not a pool
	 * connection).
	 * <p>
	 * Oracle: {@code type} is the collection type, and the {@code oracle.sql.ARRAY} is created on {@code con} by
	 * reflection, for a driver that is not on this framework's compile classpath. A driver that has neither
	 * {@code getInnermostDelegate} nor {@code oracle.sql.ARRAY} fails here.
	 * <p>
	 * PostgreSQL: {@code type} is the element type ({@code bigint}, {@code text}, a trailing {@code []} is allowed), and
	 * the array is created with {@code createArrayOf} on the connection that runs the query, because a PostgreSQL
	 * array belongs to the connection that created it. {@code value} is an object array, a primitive array or a
	 * collection; null binds a null array.
	 * <p>
	 * MySQL has no array type: the call reports that and binds null.
	 */
	public void setBindVarArray(String name, String type, Object value, Connection con)
	{
		String database = con instanceof SkylinConnection ? ((SkylinConnection) con).getDataSource().getType() : am.getDataSourceType();
		if (database.equals("postgresql"))
		{
			setBindVar(name, java.sql.Array.class, value == null ? null : new PostgresArray(type, arrayElements(value)));
			return;
		}
		if (database.equals("mysql"))
		{
			am.error("Could not bind the array " + name + " in view " + getClass().getSimpleName() + ": a MySQL database has no array type.");
			setBindVar(name, (Class) null, null);
			return;
		}
		Object insertParameter = null;
		Class arrayClass = null;
		try
		{
			Method innermost = con.getClass().getMethod("getInnermostDelegate", new Class[]{});
			innermost.setAccessible(true);
			Connection raw = (Connection) innermost.invoke(con, new Object[]{});
			Class descriptorClass = Class.forName("oracle.sql.ArrayDescriptor");
			Method createDescriptor = descriptorClass.getMethod("createDescriptor", String.class, Connection.class);
			Object descriptor = createDescriptor.invoke(null, type, raw);
			arrayClass = Class.forName("oracle.sql.ARRAY");
			insertParameter = arrayClass.getConstructor(descriptorClass, Connection.class, Object.class)
				.newInstance(descriptor, raw, value);
		}
		catch (Exception e)
		{
			Throwable reported = e.getCause() == null ? e : e.getCause();
			am.error(am.logDatabaseError("Could not bind the Oracle array " + name + " in view " + getClass().getSimpleName(), reported));
		}
		setBindVar(name, arrayClass, insertParameter);
	}

	private record PostgresArray(String elementType, Object[] elements)
	{
		PostgresArray
		{
			if (elementType.endsWith("[]"))
			{
				elementType = elementType.substring(0, elementType.length() - 2);
			}
		}
	}

	static Object[] arrayElements(Object value)
	{
		if (value instanceof Object[] elements)
		{
			return elements;
		}
		if (value instanceof Collection<?> elements)
		{
			return elements.toArray();
		}
		if (value.getClass().isArray())
		{
			Object[] elements = new Object[java.lang.reflect.Array.getLength(value)];
			for (int i = 0; i < elements.length; i++)
			{
				elements[i] = java.lang.reflect.Array.get(value, i);
			}
			return elements;
		}
		throw new IllegalArgumentException("An array bind needs an array or a collection, not a " + value.getClass().getName());
	}
	
	public void setBindVar(String name, Class type) 
	{
		boolean found = false;
		for (int i = 0; i < bindingNames.size();i++)
		{
			if (bindingNames.get(i).equals(name))
			{
				bindingTypes.set(i, type);
				bindingValues.set(i, null);
				found = true;
			}
		}
		if (!found)
		{
			throw new SkylinException(getAM(),"No bind var named " + name + " exists in view object " + getClass().getSimpleName());
		}
	}
	
	
	public void setBindVar(String name, Object value)
	{
		boolean found = false;
		for (int i = 0; i < bindingNames.size();i++)
		{
			if (bindingNames.get(i).equals(name))
			{
				bindingTypes.set(i, null);
				bindingValues.set(i, value);
				found = true;
			}
		}
		if (!found)
		{
			throw new SkylinException(getAM(),"No bind var named " + name + " exists in view object " + getClass().getSimpleName());
		}
	}
	
	
	public Object getBindVar(String name)
	{
		for (int i = 0; i < bindingNames.size();i++)
		{
			if (bindingNames.get(i).equals(name))
			{
				return bindingValues.get(i);
			}
		}
		throw new SkylinException(getAM(),"No bind var named " + name + " exists in view object " + getClass().getSimpleName());
	}
	
	/*
	public Class getBindVarType(String name)
	{
		for (int i = 0; i < bindingNames.size();i++)
		{
			if (bindingNames.get(i).equals(name))
			{
				return bindingTypes.get(i);
			}
		}
		throw new SkylinException(getAM(),"No bind var named " + name + " exists in view object " + getClass().getSimpleName());
	}*/
	
	public boolean hasBindVar(String name)
	{
		for (int i = 0; i < bindingNames.size();i++)
		{
			if (bindingNames.get(i).equals(name))
			{
				return true;
			}
		}
		return false;
	}
	
	public void addBindVar(String name)
	{
		bindingNames.add(name);
		bindingValues.add(null);
	}
	
	public void setBindVarsFromViewRow(ViewRow row)
	{
		for (int i = 0; i < bindingNames.size();i++)
		{
			loop:
			for (int j = 0; j < row.view.columnNames.length;j++)
			{
				//System.out.println("comparing " + bindingNames.get(i) + " to " + row.view.columnNames[j]);
				if (bindingNames.get(i).equals(row.view.columnNames[j]))
				{
					bindingTypes.set(i, row.view.columnTypes[j]);
					bindingValues.set(i, row.values.get(bindingNames.get(i)));
					//System.out.println("setting " + bindingNames.get(i) + " from view row");
					break loop;
				}
			}
		}
	}
	
	public void setBindVarsFromView(View view)
	{
		for (int i = 0; i < bindingNames.size();i++)
		{
			loop:
			for (int j = 0; j < view.bindingNames.size();j++)
			{
				if (bindingNames.get(i).equals(view.bindingNames.get(j)))
				{
					bindingValues.set(i, view.bindingValues.get(j));
					break loop;
				}
			}
		}
	}
	
	public void setRowType(Class type)
	{
		if (!ViewRow.class.isAssignableFrom(type))
		{
			new SkylinException(getAM(),"CANNOT SET ROW TYPE: " + getClass().getSimpleName() + " is a sub class of View. A sub class of View needs a sub class of ViewRow as its rowtype. "+type.getName() + " is not an subclass of ViewRow");
		}
		if (columnNames.length == 0 && !freeColumns)
		{
			setRowTypeLater = type;
			return;
		}
		
		rowType = type;
		
		
		/*
		if (checkBoxes.size() > 0)
		{
			throw new SkylinException(getAM(),"CANNOT SET CHECKBOX: view " + getClass().getSimpleName() + " does not contain a field named " + checkBoxes.get(0));
		}
		*/
	}

	
	public void setEditableColumns(String... c)
	{
		if (freeColumns)
		{
			throw new SkylinException(getAM(),"setEditableColumns not yet supported in free columns mode");
		}
		if (columnNames.length == 0)
		{
			setEditableColumnsLater = c;
			return;
		}
		ArrayList<String> cc = new ArrayList<String>();
		for (String s:c)
		{
			cc.add(s);
		}
		columnEditable = new boolean[columnNames.length];
		for(int i = 0; i < columnNames.length;i++)
		{
			loop:
			for (int j = 0; j < cc.size();j++)
			{
				if (columnNames[i].equals(cc.get(j)))
				{
					columnEditable[i] = true;
					cc.remove(j);
					break loop;
				}
			}
		}
		if (cc.size() > 0)
		{

			new SkylinException(getAM(),"CANNOT SET EDITABLE COLUMN: " + " no field named " + cc.get(0) + " exists in view " + getClass().getSimpleName());
		}
	}
	
	public void setNotEditableColumns(String... c)
	{
		if (freeColumns)
		{
			throw new SkylinException(getAM(),"setNotEditableColumns not yet supported in free columns mode");
		}
		if (columnNames.length == 0)
		{
			reverseEditableColumnsLater = true;
			setEditableColumnsLater = c;
			return;
		}
		ArrayList<String> cc = new ArrayList<String>();
		for (String s:c)
		{
			cc.add(s);
		}
		columnEditable = new boolean[columnNames.length];
		for(int i = 0; i < columnNames.length;i++)
		{
			columnEditable[i] = true;
			loop:
			for (int j = 0; j < cc.size();j++)
			{
				if (columnNames[i].equals(cc.get(j)))
				{
					columnEditable[i] = false;
					cc.remove(j);
					break loop;
				}
			}
		}
		if (cc.size() > 0)
		{

			new SkylinException(getAM(),"CANNOT SET NOT EDITABLE COLUMN: " + " no field named " + cc.get(0) + " exists in view " + getClass().getSimpleName());
		}
	}
	
	public Class getRowType()
	{
		if (rowType != null)
		{
			return rowType;
		}
		return ViewRow.class;
	}
	
	/*
	public Class getRowAccessType()
	{
		return rowAccessType;
	}
	*/

	
	public int getColumnIndex(String name)
	{
		for (int i = 0; i < columnNames.length;i++)
		{
			if (columnNames[i].equals(name))
			{
				return i;
			}
		}
		return -1;
	}

	public final List<ViewRow> getRows()
	{
		return rows;
	}
	
	public List<ViewRow> getRowsBetween(int start, int end)
	{
		ArrayList<ViewRow> ret = new ArrayList<ViewRow>();
		if (start > end || start > rows.size() - 1)
		{
			return ret;
		}
		if (end >= rows.size())
		{
			end = rows.size();
		}
		for (int i = start; i < end;i++)
		{
			ret.add(rows.get(i));
		}
		return ret;
	}

	public void removeCurrentRow()
	{
		if (currentRowIndex != -1)
		{
			rows.remove(currentRowIndex);
			currentRowIndex = -1;
		}
	}
	
	public void remove(ViewRow row)
	{
		if (getCurrentRow() == row)
		{
			currentRowIndex = -1;
		}
		boolean shift = currentRowIndex > rows.indexOf(row);
		rows.remove(row);
		if (shift && currentRowIndex != -1)
		{
			currentRowIndex--;
		}
	}

	public boolean hasColumn(String name) 
	{
		for (int i = 0; i < columnNames.length;i++)
		{
			if (name.equals(columnNames[i]))
			{
				return true;
			}
		}
		return false;
	}

	/** Two columns that FileUpload may fill in new rows of this view, for a caller that sends the token. */
	public record FileUploadGrant(String nameColumn, String blobColumn, String token)
	{
	}

	/**
	 * Lets FileUpload add rows to this view, with the file name in nameColumn and the file in blobColumn, and returns the
	 * token a caller must send. FileArea calls it each time it renders, with its element id as the owner, and puts the
	 * token in the page. The new token replaces the owner's previous one, so an upload sent with a token from an earlier
	 * render is refused.
	 */
	public String allowFileUpload(String owner, String nameColumn, String blobColumn)
	{
		if (!hasColumn(nameColumn) || !hasColumn(blobColumn) || getColumnType(blobColumn) != SkylinBlob.class)
		{
			throw new IllegalArgumentException("View " + name + " needs a column " + nameColumn + " and a blob column " + blobColumn + " for a file upload");
		}
		byte[] random = new byte[32];
		TOKENS.nextBytes(random);
		FileUploadGrant grant = new FileUploadGrant(nameColumn, blobColumn, HexFormat.of().formatHex(random));
		synchronized (fileUploadGrants)
		{
			fileUploadGrants.put(owner, grant);
		}
		return grant.token();
	}

	/** Withdraws the owner's grant of allowFileUpload: FileArea calls it when it draws another view. */
	public void revokeFileUpload(String owner)
	{
		synchronized (fileUploadGrants)
		{
			fileUploadGrants.remove(owner);
		}
	}

	/** The grant of allowFileUpload whose token this is, compared in constant time, or null. */
	public FileUploadGrant getFileUploadGrant(String token)
	{
		if (token == null)
		{
			return null;
		}
		byte[] candidate = token.getBytes(StandardCharsets.UTF_8);
		synchronized (fileUploadGrants)
		{
			for (FileUploadGrant grant:fileUploadGrants.values())
			{
				if (MessageDigest.isEqual(grant.token().getBytes(StandardCharsets.UTF_8), candidate))
				{
					return grant;
				}
			}
		}
		return null;
	}


	public final void initInternal() {
		genColumns();
		//createValidators();
		createSqlColumnNames();
		initialized = true;
	}

	private void createSqlColumnNames() 
	{
		columnSqlNames = new String[columnNames.length];
		for (int i = 0; i < columnNames.length;i++)
		{
			String name = columnNames[i];
			String sqlName = "";
			for (int j = 0; j < name.length();j++)
			{
				if (Character.isUpperCase(name.charAt(j)))
				{
					sqlName += "_";
				}
				sqlName += name.charAt(j);
			}
			columnSqlNames[i] = sqlName.toUpperCase();
		}
	}

	public void setCheckBox(String column, String yes,String no)
	{
		checkBoxes.add(column);
		this.yes.add(yes);
		this.no.add(no);

	}
	public void setCheckbox(String column, String yes,String no)
	{
		setCheckBox(column,yes,no);
	}
	
	//deprecated use getView
	public View getViewObject(String name)
	{
		return am.getViewObject(name);
	}
	
	public View getView(String name)
	{
		return am.getView(name);
	}

	public void setFilterSql(String sqlString, ArrayList values) 
	{
		filterSql = sqlString;
		filterSqlvalues = values;
		executeQuery();
	}

	public String getSqlName(String name) 
	{
		for (int i = 0;i < columnSqlNames.length; i++)
		{
			if(columnNames[i].equals(name))
			{
				return columnSqlNames[i];
			}
		}
		return null;
	}
	
	public ViewRow newRow()
	{
		try
		{
			ViewRow r = (ViewRow) getRowType().getDeclaredConstructor(View.class).newInstance(this);
			r.initNew();
			r.init();
			initNewRow(r);
			return r;
		}
		catch (Exception e)
		{
			e.printStackTrace();
		}
		return null;
	}
	
	public void initNewRow(ViewRow r) 
	{

	}

	public ViewRow newRow(int index)
	{
		try
		{
			ViewRow r = newRow();
			rows.remove(rows.size()-1);
			rows.add(index, r);
			if (index <= currentRowIndex)
			{
				currentRowIndex++;
			}
			return r;
		}
		catch (Exception e)
		{
			e.printStackTrace();
		}
		return null;
	}
	
	/*
	public void pivot()
	{
		while (rows.size() < columnNames.length)
		{
			try
			{
				getRowType().getDeclaredConstructor(View.class).newInstance(this);
			}
			catch (Exception e)
			{
				e.printStackTrace();
			}
		}
		ArrayList<Object[]> values = new ArrayList<Object[]>();
		for (ViewRow r:rows)
		{
			Object[] v = new Object[r.values.length];
			System.arraycopy(r.values, 0, v, 0, v.length);
			values.add(v);
		}

		

		for (int i = 0; i < columnNames.length;i++)
		{
			for (int j = 0; j < Math.min(columnNames.length, rows.size());j++)
			{
				rows.get(j).setValueInternal(i, values.get(i)[j]);
			}
		}

	}
	*/
	public ViewRow getRow(int index)
	{
		if (index > -1 && index < rows.size())
		{
			return rows.get(index);
		}
		return null;
	}
	
	@Deprecated
	/*
	 * use getFrist() instead
	 */
	public ViewRow first()
	{
		return getRow(0);
	}
	
	public ViewRow getFirst()
	{
		return getRow(0);
	}
	
	public ViewRow getLast()
	{
		return getRow(getSize() - 1);
	}
	
	public void setCurrentRow(ViewRow row)
	{
		if (row == null)
		{
			setCurrentRow(-1);
			return;
		}
		setCurrentRow(row.getIndex());
	}
	
	public void setCurrentRowByKey(Object rowKey)
	{
        for (int i = 0; i < rows.size();i++)
        {
            if (rows.get(i).getKey().equals(rowKey)) 
            {
        		setCurrentRow(rows.get(i));
                return;
            }
        }
        setCurrentRow(null);
	}
	
	public ViewRow getRow(Object rowKey)
	{
        for (int i = 0; i < rows.size();i++)
        {
            if (rowKey.equals(rows.get(i).getKey())) 
            {
                return rows.get(i);
            }
        }
        return null;
	}
	
	public ArrayList<ViewRow> getRowsWhere(Object a, Object b)//for calling from php
	{
		return getRowsWhere(new Object[]{a, b});
	}
	
	public ArrayList<ViewRow> getRowsWhere(Object a, Object b,Object c, Object d)//for calling from php
	{
		return getRowsWhere(new Object[]{a, b,c,d});
	}
	
	public ArrayList<ViewRow> getRowsWhere(Object a, Object b,Object c, Object d,Object e, Object f)//for calling from php
	{
		return getRowsWhere(new Object[]{a, b,c,d,e,f});
	}
	
	public ArrayList<ViewRow> getRowsWhere(Object... v)
	{
		ArrayList<ViewRow> ret = new ArrayList<ViewRow>();
		loop:
		for (ViewRow r:rows)
		{
			for (int i = 0; i < v.length;i+=2)
			{
				if (v[i+1] == null)
				{
					if (r.getValue((String)v[i]) != null)
					{
						continue loop;
					}
				}
				else if (!v[i+1].equals(r.getValue((String)v[i])))
				{		
					continue loop;
				}
			}
			ret.add(r);
		}
		return ret;
	}
	
	public AM getAM()
	{
		return am;
	}
	
	public String getName()
	{
		return name;
	}

/*
	public void setCurrentColumn(String c) 
	{
		if(c != null)
		{
			currentColumnIndex = getColumnIndex(c);
		}
		else
		{
			currentColumnIndex = -1;
		}
	}*/

	/*
	public void filldown()
	{
		System.out.println("t1: " + currentRowIndex + ", " + currentColumnIndex);
		if (currentRowIndex == -1 || currentColumnIndex == -1)
		{
			return;
		}
		Object value = rows.get(currentRowIndex).getValue(currentColumnIndex);
		if (value == null)
		{
			return;
		}
		block:
		for (int i = currentRowIndex + 1; i < rows.size();i++)
		{
			ViewRow r = rows.get(i);
			if (r.getValue(currentColumnIndex) != null || !r.isUpdateable(currentColumnIndex))
			{
				continue block;
			}	
			try
			{
				r.validate(i, value);
				r.setValue(currentColumnIndex, value);
			}
			catch (Exception e)
			{
				
			}
			
		}
	}
	*/

	
	public ViewRow getLocalRowByLinkId(long id)
	{
		//replace with binary tree search maybe
		for (int i = 0; i < rows.size();i++)
		{
			if (rows.get(i).getLocalLinkId() == id)
			{
				return rows.get(i);
			}
		}	
		return null;
	}

	
	public ViewRow getRowByLinkId(String fullId)
	{
		LinkedList<Integer> chain = new LinkedList<Integer>();
		String[] s = fullId.split("x");
		for (String id:s)
		{
			chain.add(Integer.parseInt(id));
		}
		return getRootView().getRowByLinkChain(chain);
	}
	
	public ViewRow getRowByLinkChain(LinkedList<Integer> chain)
	{
		ViewRow row = getLocalRowByLinkId(chain.poll());
		if (chain.isEmpty())
		{
			return row;
		}
		return row.getLocalViewByLinkId(chain.poll()).getRowByLinkChain(chain);
	}
	
	public View getRootView()
	{
		if (owner == null)
		{
			return this;
		}
		return owner.getView().getRootView();
	}
	
	public boolean isMode(int m)
	{
		if (0 == m)
		{
			return true;
		}
		return false;
	}
	public boolean isMode(int a, int b)
	{
		if (0 == a || 0 == b)
		{
			return true;
		}
		return false;
	}
	
	public String debug_printAllBindVars()
	{
		String ret = "";
		for (int i = 0; i < bindingNames.size();i++)
		{
			ret += bindingNames.get(i) + "   " + bindingValues.get(i);
		}
		return ret;
	}
	
	public void setReadOnly(boolean r)
	{
		readOnly = r;
	}
	
	public boolean getReadOnly()
	{
		return readOnly;
	}
	
	//for calling from PHP via the skylin bridge since it doesnt support varargs yet.
	public View getLinkedView(Class viewClass){return getLinkedView(viewClass,new String[]{});}
	public View getLinkedView(Class viewClass,String a){return getLinkedView(viewClass,new String[]{a});}
	public View getLinkedView(Class viewClass,String a,String b){return getLinkedView(viewClass,new String[]{a,b});}
	public View getLinkedView(Class viewClass,String a,String b,String c){return getLinkedView(viewClass,new String[]{a,b,c});}
	public View getLinkedView(Class viewClass,String a,String b,String c,String d){return getLinkedView(viewClass,new String[]{a,b,c,d});}
	public View getLinkedView(Class viewClass,String a,String b,String c,String d, String e){return getLinkedView(viewClass,new String[]{a,b,c,d,e});}
	
	public View getLinkedView(Class viewClass,String... args)
	{
		ViewRow cur = getCurrentRow();
		if (cur == null)
		{
			return null;
		}
		return cur.getLinkedView(viewClass, args);
	}
	
	public View getLinkedView(String instanceName)
	{
		ViewRow cur = getCurrentRow();
		if (cur == null)
		{
			return null;
		}
		return cur.getLinkedView(instanceName);
	}
	
	public void linkChain(ArrayList<Integer> chain)
	{
		if (owner != null)
		{
			owner.linkChain(chain);
			chain.add(linkId);
		}
	}
	
	public int getLocalLinkId()
	{
		return linkId;
	}
	
	public void addDefaultLink(String col, String var)//,Class type remove comments when sure that type is no longer needed.
	{
		if (defaultLinkCol == null)
		{
			defaultLinkCol = new ArrayList<String>();
			defaultLinkBindVar = new ArrayList<String>();
			//defaultLinkBindVarType = new ArrayList<Class>();
		}
		defaultLinkCol.add(col);
		defaultLinkBindVar.add(var);
		//defaultLinkBindVarType.add(type);
		
	}
	
	/*
	public void noGenCache()
	{
		noGenCache = true;
	}*/
	
	public void setColumnTypes(Class... classes)
	{
		columnTypes = classes;
		if (columnNames.length > 0 && columnTypes.length != columnNames.length)
		{
			//throw new SkylinException(getAM(),"column names and columnTypes have different lengths in view object " + getClass().getName());
			LOG.warn("column names and columnTypes have different lengths in view object " + getClass().getName());
		}
	}
	
	public void setColumnNames(String... names)
	{
		columnNames = names;
		if (columnTypes.length > 0 && columnTypes.length != columnNames.length)
		{
			//throw new SkylinException(getAM(),"column names and columnTypes have different lengths in view object " + getClass().getName());
			LOG.warn("column names and columnTypes have different lengths in view object " + getClass().getName());
		}
		if (rowType == null && setRowTypeLater != null)
		{
			setRowType(setRowTypeLater);
			setRowTypeLater = null;
		}
	}
	
	public void addColumn(String name, Class type)
	{
		LOG.warn("addColumn: todo");
	}
	
	public String[] getColumnNames()
	{
		return columnNames;
	}
	
	public Class[] getColumnTypes()
	{
		//return columnTypes;
		Class[] ret = new Class[columnTypes.length];
		for (int i = 0; i < ret.length;i++)
		{
			ret[i] = getColumnType(i);
		}
		return ret;
	}
	
	public ViewRow getOwner()
	{
		return owner;
	}
	
	public void clearBindVarValues()
	{
		for (int i = 0; i < bindingValues.size(); i++)
		{
			bindingValues.set(i, null);
		}
	}
	
	public void enableFreeColumns()
	{
		freeColumns  = true;
		if (setRowTypeLater != null)
		{
			rowType = setRowTypeLater;
			setRowTypeLater = null;
		}
	}
	
	public boolean isFreeColumnsEnabled() 
	{
		return freeColumns;
	}
	
	public void fromJ(J json)
	{
		fromJ(json,null);
	}
	
	public void fromJ(String json)
	{
		fromJ(J.fromString(json),null);
	}
	
	public void fromJ(String json,JToViewConfig config)
	{
		fromJ(J.fromString(json),config);
	}
	
	public void fromJ(J json,JToViewConfig config)
	{
		if (json.isMap())
		{
			//new SkylinException(getAM(),"JsonView " + getClass().getName() + " needs an array object but an map was provided.");
			json = J.A(json);
		}
		
		for (J j:json.valuesj())
		{
			ViewRow row = newRow();
			row.fromJ(j,config);
		}
	}
	
	public J toJ()
	{
		return toJ(null);
	}
	
	public J toJ(ViewToJConfig config)
	{
		J ret = J.A();
		
		for (ViewRow r:rows)
		{
			ret.add(r.toJ(config));
		}
		
		return ret;
	}

	public boolean isSelectable() 
	{
		return isSelectable ;
	}
	
	public void setSelectable(boolean b)
	{
		isSelectable = b;
	}
	
	public Class getColumnType(String name)
	{
		int i = getColumnIndex(name);
		if (i == -1)return string;
		return columnTypes[i];
	}
	
	public final Class getColumnType(int i)
	{
		return getColumnType(columnNames[i]);
	}
	
	public String getCurrentCol()
	{
		return currentCol;
	}
	
	public void setCurrentCol(String s)
	{
		currentCol = s;
	}
	
	public boolean isColSelectable(String col)
	{
		return false;
	}
	
	public List<ViewRow> getRowsForTableSorted(String layout)
	{
		return getRowsSorted();
	}
	
	public List<ViewRow> getRowsForTable(String layout)
	{
		return getRows();
	}
	
	
	public final Object[] getRowsBetweenForTableSorted(int start, int end, String layout)
	{
		Object[] ret = new Object[2];
		List<ViewRow> rows = getRowsForTableSorted(layout);
		ret[0] = rows.size();
		
		ArrayList<ViewRow> retList = new ArrayList<ViewRow>();
		ret[1] = retList;
		if (start > end || start > rows.size() - 1)
		{
			return ret;
		}
		if (end >= rows.size())
		{
			end = rows.size();
		}
		for (int i = start; i < end;i++)
		{
			retList.add(rows.get(i));
		}
		return ret;
	}
	
	public int getSizeForTable(String layout)
	{
		return getRowsForTable(layout).size();
	}

	public void moveCol(String from, String to)
	{
		
	}

	public void validateAll() throws SQLException, ValidationException {
		for (ViewRow r:getRows())
		{
			r.validateAll();
		}
	}
	
	public final boolean isAllValid()
	{
		try
		{
			validateAll();
		}
		catch (Exception e)
		{
			return false;
		}
		return true;
	}
	public BigDecimal sum(String col)
	{
		return sum(col,null,true);
	}
	public BigDecimal sum(String col,Integer dec)
	{
		return sum(col,dec,true);
	}
	public BigDecimal sum(String col,Integer dec,boolean onlyTableVisable)
	{
		List<ViewRow> rows;
		if (onlyTableVisable)
		{
			rows = getRowsForTable(null);
		}
		else
		{
			rows = getRows();
		}
		BigDecimal total = new BigDecimal(0);
		for (ViewRow r:rows)
		{
			Object o = r.getValue(col);
			if (o != null && o instanceof BigDecimal)
			{
				if (dec == null)
				{
					total = total.add((BigDecimal) o);
				}
				else
				{
					total = total.add(((BigDecimal) o).setScale(dec, RoundingMode.HALF_UP));
				}
			}
		}
		return total;
	}
	
	public void setSort(String col,String dir)
	{
		if ("nosort".equals(dir))
		{
			sortOnCol = null;
			sortDir = null;
			return;
		}
		sortOnCol = col;
		sortDir = dir;
	}
	
	public String getSortCol()
	{
		return sortOnCol;
	}
	
	public String getSortDir()
	{
		return sortDir;
	}
	
	//bubble sort. consider something more optimized.
	public final List<ViewRow> getRowsSorted()
	{
		String colAndDir[] = determineSortColAndDir();
		if (colAndDir == null)
		{
			return getRowsForTable(null);
		}
		String sortOnCol = colAndDir[0];
		String sortDir = colAndDir[1];

		List<ViewRow> ret = new ArrayList(getRowsForTable(null));
		boolean asc = "asc".equals(sortDir);
		boolean swapped;
		//int temp = 0;
		do 
		{
			swapped = false;
			//System.out.println(temp);temp++;
			for (int i = 0; i < ret.size()-1;i++)
			{
				Object a = ret.get(i).getValue(sortOnCol);
				Object b = ret.get(i+1).getValue(sortOnCol);
				if (a == null && b == null) continue;
				boolean swap;
				if (a == null)
				{
					swap = true;
				}
				else if (b == null)
				{
					swap = false;
				}
				else if (a instanceof BigDecimal && b instanceof BigDecimal)
				{
					int r = ((BigDecimal)a).compareTo(((BigDecimal)b));
					if (r == 0)continue;
					if (r < 0) 
					{
						swap = true;
					}
					else
					{
						swap = false;
					}
				}
				else
				{
					int r = a.toString().compareTo(b.toString());
					if (r == 0)continue;
					if (r > 0) 
					{
						swap = true;
					}
					else
					{
						swap = false;
					}
				}
				
				if (asc)
				{
					swap = !swap;
				}
				if (swap)
				{
					Collections.swap(ret, i, i+1);
					swapped = true;
				}
			}
		}
		while (swapped);
		return ret;
	}
	
	private String[] determineSortColAndDir() {
		if (sortOnCol != null) return new String[] {sortOnCol,sortDir};
		if (owner != null)return owner.view.determineSortColAndDir();
		return null;
	}

	public void setSortableColumns(String... cols)
	{
		sortableCols = cols;
	}
	
	public boolean canSortOn(String col)
	{
		if (sortableCols == null) return true;
		for (String s:sortableCols)
		{
			if (col.equals(s))return true;
		}
		return false;
	}
	
	public void applySort() {
		rows = (ArrayList<ViewRow>) getRowsSorted();
	}

	@Override
	public Object handleVirtualMethodCall(String name, Object[] params, boolean[] matchFound) {
		
		if (hasColumn(name))
		{
			matchFound[0] = true;
		}
		else
		{
			return null;
		}
		
		ViewRow row = null;
		if (params.length == 0)
		{
			row = getCurrentRow();
		}
		else if (params.length == 1)
		{
			int rowIndex = Integer.parseInt(params[0]+"");
			if (rows.size() > rowIndex && rowIndex >= 0)
			{
				row = getRowAtIndex(rowIndex);
			}
			else
			{
				row = null;
			}
		}


		if (row != null)
		{	
			return row.getValue(name);
		}

		
		return null;
	}
}
