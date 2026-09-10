package com.closetmuse.dao;
import com.closetmuse.service.Passwords;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.*;

public final class Database {
    public static Connection connect() throws SQLException {
        return DriverManager.getConnection(System.getenv().getOrDefault("DB_URL","jdbc:h2:./data/closet-muse;MODE=MySQL;DATABASE_TO_LOWER=TRUE"), System.getenv().getOrDefault("DB_USER","sa"),System.getenv().getOrDefault("DB_PASSWORD",""));
    }
    public static void initialize() throws Exception {
        Files.createDirectories(Path.of("data/uploads"));
        try(var c=connect(); var stream=Database.class.getResourceAsStream("/schema.sql")) {
            String schema=new String(stream.readAllBytes(),StandardCharsets.UTF_8);
            for(String sql:schema.split(";")) if(!sql.isBlank()) try(var s=c.createStatement()){s.execute(sql);}
            addColumn(c,"caption","VARCHAR(180) NOT NULL DEFAULT ''");
            addColumn(c,"sticker","VARCHAR(20) NOT NULL DEFAULT ''");
            if("true".equals(System.getenv("IMPORT_H2"))&&c.getMetaData().getURL().startsWith("jdbc:mysql:")&&Dao.one(c,"SELECT id FROM users LIMIT 1")==null&&Files.exists(Path.of("data/closet-muse.mv.db")))LegacyImport.copy(c);
            if(Dao.one(c,"SELECT id FROM users LIMIT 1")!=null){dressCollection(c);seedCatalog(c);return;}
            c.setAutoCommit(false);
            try {
                Dao.insert(c,"INSERT INTO users(name,email,password_hash,role) VALUES(?,?,?,?)","Studio Admin","admin@closetmuse.local",Passwords.hash(System.getenv().getOrDefault("ADMIN_PASSWORD","Admin@12345")),"ADMIN");
                long user=Dao.insert(c,"INSERT INTO users(name,email,password_hash,role) VALUES(?,?,?,?)","Riya","riya@closetmuse.local",Passwords.hash("Muse@12345"),"CLIENT");
                for(String name:new String[]{"Tops","Bottoms","Dresses","Shoes","Bags","Accessories"})Dao.insert(c,"INSERT INTO labels(kind,name) VALUES('category',?)",name);
                for(String name:new String[]{"Summer","Rainy","Winter","All season"})Dao.insert(c,"INSERT INTO labels(kind,name) VALUES('season',?)",name);
                for(String name:new String[]{"College","Casual","Party","Formal","Wedding","Travel","Date"})Dao.insert(c,"INSERT INTO labels(kind,name) VALUES('occasion',?)",name);
                String[][] items={{"The everyday blouse","Tops","Summer","Blush","blouse"},{"Sunday wide-leg jeans","Bottoms","All season","Blue","jeans"},{"Little lilac dress","Dresses","Summer","Lilac","dress"},{"City-day sneakers","Shoes","All season","Cream","shoes"},{"The coffee-run tote","Bags","All season","Tan","bag"},{"Golden hour necklace","Accessories","All season","Gold","necklace"},{"Cloud-soft cardigan","Tops","Winter","Lilac","cardigan"},{"After-hours heels","Shoes","All season","Pink","heels"}};
                for(var i:items)Dao.insert(c,"INSERT INTO clothing(user_id,name,category_id,season_id,color,notes,image) VALUES(?,?,?,?,?,?,?)",user,i[0],label(c,"category",i[1]),label(c,"season",i[2]),i[3],"A little favorite from my wardrobe.","/assets/"+i[4]+".svg");
                long outfit=Dao.insert(c,"INSERT INTO outfits(user_id,name,occasion_id,season_id,favorite) VALUES(?,?,?,?,TRUE)",user,"Coffee & campus",label(c,"occasion","College"),label(c,"season","Summer"));
                for(var row:Dao.list(c,"SELECT id FROM clothing WHERE user_id=? AND name IN ('The everyday blouse','Sunday wide-leg jeans','City-day sneakers','The coffee-run tote')",user))Dao.insert(c,"INSERT INTO outfit_items VALUES(?,?)",outfit,row.get("id"));
                Dao.insert(c,"INSERT INTO announcements(title,body) VALUES(?,?)","A little closet reset","Make room for your favorites. Build a look you love, then give it a day on your calendar.");
                Dao.insert(c,"INSERT INTO rules(season_id,occasion_id,category_id,tip) VALUES(?,?,?,?)",label(c,"season","Summer"),label(c,"occasion","Casual"),label(c,"category","Tops"),"Start with a light top and build a breathable, easygoing look.");
                Dao.update(c,"INSERT INTO settings VALUES('banner',?)","A little more you. A little less what to wear.");
                c.commit();
                dressCollection(c);
                seedCatalog(c);
            } catch(Exception e){c.rollback();throw e;}
        }
    }
    /** Versioned, non-destructive enhancement for existing local databases. */
    private static void addColumn(Connection c,String name,String type)throws SQLException{
        try(var s=c.prepareStatement("SELECT * FROM clothing WHERE 1=0");var rs=s.executeQuery()){
            var md=rs.getMetaData();for(int i=1;i<=md.getColumnCount();i++)if(md.getColumnName(i).equalsIgnoreCase(name))return;
        }
        try(var s=c.createStatement()){s.execute("ALTER TABLE clothing ADD COLUMN "+name+" "+type);}
    }
    private static void seedCatalog(Connection c)throws SQLException{
        if(Dao.one(c,"SELECT setting_key FROM settings WHERE setting_key='catalog_v1'")!=null)return;
        var category=Dao.one(c,"SELECT id FROM labels WHERE kind='category' AND name='Dresses'");
        var season=Dao.one(c,"SELECT id FROM labels WHERE kind='season' AND name='Summer'");
        if(category==null||season==null)return;
        boolean auto=c.getAutoCommit();c.setAutoCommit(false);
        try{
            String[][] items={{"Little lilac dress","Lilac","lilac-dress","For slow afternoons and main-character moments.","dreamy"},{"Rose-hour satin dress","Rose","rose-dress","A little satin. A lot of confidence.","party"},{"Sunday in bloom","Ivory floral","floral-dress","Wear a little sunshine, wherever the day goes.","bloom"}};
            for(var d:items)Dao.insert(c,"INSERT INTO catalog(name,category_id,season_id,color,image,caption,sticker) VALUES(?,?,?,?,?,?,?)",d[0],category.get("id"),season.get("id"),d[1],"/assets/photos/"+d[2]+".png",d[3],d[4]);
            Dao.insert(c,"INSERT INTO settings VALUES('catalog_v1','installed')");c.commit();
        }catch(SQLException e){c.rollback();throw e;}finally{c.setAutoCommit(auto);}
    }
    private static void dressCollection(Connection c)throws SQLException{
        if(Dao.one(c,"SELECT setting_key FROM settings WHERE setting_key='dress_collection_v1'")!=null)return;
        boolean auto=c.getAutoCommit();c.setAutoCommit(false);
        try{
            var demo=Dao.one(c,"SELECT id FROM users WHERE email='riya@closetmuse.local' AND role='CLIENT'");
            var category=Dao.one(c,"SELECT id FROM labels WHERE kind='category' AND name='Dresses'");
            var summer=Dao.one(c,"SELECT id FROM labels WHERE kind='season' AND name='Summer'");
            if(demo!=null&&category!=null&&summer!=null){
                Object uid=demo.get("id");
                Dao.update(c,"UPDATE clothing SET image=?,caption=?,sticker=? WHERE user_id=? AND name='Little lilac dress' AND image='/assets/dress.svg'","/assets/photos/lilac-dress.png","For slow afternoons and main-character moments.","dreamy",uid);
                String[][] additions={{"Rose-hour satin dress","Rose","rose-dress","A little satin. A lot of confidence.","party"},{"Sunday in bloom","Ivory floral","floral-dress","Wear a little sunshine, wherever the day goes.","bloom"}};
                for(var dress:additions)if(Dao.one(c,"SELECT id FROM clothing WHERE user_id=? AND name=?",uid,dress[0])==null)
                    Dao.insert(c,"INSERT INTO clothing(user_id,name,category_id,season_id,color,notes,image,caption,sticker) VALUES(?,?,?,?,?,?,?,?,?)",uid,dress[0],category.get("id"),summer.get("id"),dress[1],"Included sample photo. Add your own picture or personalize this piece.","/assets/photos/"+dress[2]+".png",dress[3],dress[4]);
            }
            Dao.insert(c,"INSERT INTO settings(setting_key,setting_value) VALUES('dress_collection_v1','installed')");c.commit();
        }catch(SQLException e){c.rollback();throw e;}finally{c.setAutoCommit(auto);}
    }
    private static Object label(Connection c,String kind,String name)throws SQLException{return Dao.one(c,"SELECT id FROM labels WHERE kind=? AND name=?",kind,name).get("id");}
}
