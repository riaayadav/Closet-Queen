package com.closetmuse.dao;
import java.sql.*;
import java.util.*;

/** One-time import into an EMPTY MySQL database. Retains IDs and password hashes. */
public final class LegacyImport {
    public static void copy(Connection target)throws SQLException{
        try(var source=DriverManager.getConnection("jdbc:h2:./data/closet-muse;MODE=MySQL;DATABASE_TO_LOWER=TRUE","sa","")){
            boolean auto=target.getAutoCommit();target.setAutoCommit(false);
            try{
                for(String table:List.of("users","labels","clothing","outfits","outfit_items","plans","feedback","announcements","rules","reports","settings","activity","catalog")){
                    try(var tables=source.getMetaData().getTables(null,null,table,null)){if(!tables.next())continue;}
                    var allowed=new HashSet<String>();
                    try(var s=target.prepareStatement("SELECT * FROM "+table+" WHERE 1=0");var rs=s.executeQuery()){
                        for(int i=1;i<=rs.getMetaData().getColumnCount();i++)allowed.add(rs.getMetaData().getColumnName(i).toLowerCase(Locale.ROOT));
                    }
                    try(var s=source.prepareStatement("SELECT * FROM "+table);var rs=s.executeQuery()){
                        var columns=new ArrayList<String>();var positions=new ArrayList<Integer>();
                        for(int i=1;i<=rs.getMetaData().getColumnCount();i++){String col=rs.getMetaData().getColumnName(i).toLowerCase(Locale.ROOT);if(allowed.contains(col)){columns.add(col);positions.add(i);}}
                        String sql="INSERT INTO "+table+" ("+String.join(",",columns)+") VALUES ("+String.join(",",Collections.nCopies(columns.size(),"?"))+")";
                        try(var insert=target.prepareStatement(sql)){
                            while(rs.next()){for(int i=0;i<positions.size();i++)insert.setObject(i+1,rs.getObject(positions.get(i)));insert.executeUpdate();}
                        }
                    }
                }
                target.commit();System.out.println("Existing wardrobe data imported into MySQL. Original H2 database retained.");
            }catch(SQLException e){target.rollback();throw e;}finally{target.setAutoCommit(auto);}
        }
    }
}
