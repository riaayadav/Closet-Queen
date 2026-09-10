package com.closetmuse.dao;
import java.sql.*;
import java.util.*;

/** JDBC DAO: every external value is bound through a PreparedStatement. */
public final class Dao {
    public static List<Map<String,Object>> list(Connection c, String sql, Object... args) throws SQLException {
        try (var statement = c.prepareStatement(sql)) {
            bind(statement,args);
            try (var rs = statement.executeQuery()) {
                var rows = new ArrayList<Map<String,Object>>();
                var md = rs.getMetaData();
                while(rs.next()) {
                    var row = new LinkedHashMap<String,Object>();
                    for(int i=1;i<=md.getColumnCount();i++) { Object v=rs.getObject(i); if(v instanceof java.sql.Date || v instanceof Timestamp) v=v.toString(); row.put(md.getColumnLabel(i).toLowerCase(Locale.ROOT),v); }
                    rows.add(row);
                }
                return rows;
            }
        }
    }
    public static Map<String,Object> one(Connection c,String sql,Object... args) throws SQLException {
        var rows=list(c,sql,args); return rows.isEmpty()?null:rows.get(0);
    }
    public static long insert(Connection c,String sql,Object... args) throws SQLException {
        try(var s=c.prepareStatement(sql,Statement.RETURN_GENERATED_KEYS)) { bind(s,args);s.executeUpdate();try(var rs=s.getGeneratedKeys()){return rs.next()?rs.getLong(1):0;} }
    }
    public static int update(Connection c,String sql,Object... args) throws SQLException {
        try(var s=c.prepareStatement(sql)) { bind(s,args);return s.executeUpdate(); }
    }
    private static void bind(PreparedStatement s,Object[] args) throws SQLException { for(int i=0;i<args.length;i++)s.setObject(i+1,args[i]); }
}
