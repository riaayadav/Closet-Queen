package com.closetmuse.service;

import com.closetmuse.dao.*;
import com.closetmuse.model.User;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;

/** MVC business layer: ownership, validation and transaction boundaries. */
public final class StudioService {
    public static final class Problem extends RuntimeException {
        public final int status;
        public Problem(int status,String message){super(message);this.status=status;}
    }
    public static void require(boolean condition,String message){if(!condition)throw new Problem(400,message);}
    public static String text(Map<String,String> p,String key,int max){String value=p.getOrDefault(key,"").trim();require(!value.isEmpty()&&value.length()<=max,"Enter a valid "+key+" (up to "+max+" characters).");return value;}
    public static String optional(Map<String,String> p,String key,int max){String value=p.getOrDefault(key,"").trim();require(value.length()<=max,key+" is too long.");return value;}
    public static long number(Map<String,String> p,String key){try{return Long.parseLong(p.getOrDefault(key,"0"));}catch(Exception e){throw new Problem(400,"Invalid "+key+".");}}
    public static String email(Map<String,String> p){String v=text(p,"email",160).toLowerCase(Locale.ROOT);require(v.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"),"Enter a valid email address.");return v;}
    public static String password(Map<String,String> p){String v=p.getOrDefault("password","");require(v.length()>=10&&v.length()<=128,"Password must contain 10 to 128 characters.");return v;}
    private static void label(Connection c,long id,String kind)throws SQLException{require(Dao.one(c,"SELECT id FROM labels WHERE id=? AND kind=?",id,kind)!=null,"Choose a valid "+kind+".");}
    private static Map<String,Object> own(Connection c,String table,long id,User user)throws SQLException{
        var row=Dao.one(c,"SELECT * FROM "+table+" WHERE id=? AND user_id=?",id,user.id());
        if(row==null)throw new Problem(404,"That record was not found in your account.");return row;
    }
    public static Map<String,Object> snapshot(Connection c,User u)throws SQLException{
        var data=new LinkedHashMap<String,Object>();data.put("user",u);
        data.put("labels",Dao.list(c,"SELECT * FROM labels ORDER BY id"));
        data.put("catalog",Dao.list(c,"SELECT c.*,l.name category,s.name season FROM catalog c JOIN labels l ON l.id=c.category_id JOIN labels s ON s.id=c.season_id ORDER BY c.id DESC"));
        data.put("clothing",Dao.list(c,"SELECT c.*, l.name category, s.name season FROM clothing c JOIN labels l ON l.id=c.category_id JOIN labels s ON s.id=c.season_id WHERE c.user_id=? ORDER BY c.id DESC",u.id()));
        var outfits=Dao.list(c,"SELECT o.*, l.name occasion, s.name season FROM outfits o JOIN labels l ON l.id=o.occasion_id JOIN labels s ON s.id=o.season_id WHERE o.user_id=? ORDER BY o.id DESC",u.id());
        for(var o:outfits)o.put("items",Dao.list(c,"SELECT c.* FROM clothing c JOIN outfit_items oi ON oi.clothing_id=c.id WHERE oi.outfit_id=?",o.get("id")));
        data.put("outfits",outfits);
        data.put("plans",Dao.list(c,"SELECT p.*,o.name outfit_name FROM plans p JOIN outfits o ON o.id=p.outfit_id WHERE p.user_id=? ORDER BY p.plan_date",u.id()));
        data.put("feedback",Dao.list(c,"SELECT * FROM feedback WHERE user_id=? ORDER BY id DESC",u.id()));
        data.put("announcements",Dao.list(c,"SELECT * FROM announcements ORDER BY id DESC"));
        data.put("rules",Dao.list(c,"SELECT r.*,s.name season,o.name occasion,c.name category FROM rules r JOIN labels s ON s.id=r.season_id JOIN labels o ON o.id=r.occasion_id JOIN labels c ON c.id=r.category_id"));
        data.put("settings",Dao.list(c,"SELECT * FROM settings"));
        if(u.role().equals("ADMIN")){
            data.put("users",Dao.list(c,"SELECT id,name,email,role,active,created_at FROM users ORDER BY id DESC"));
            data.put("allClothing",Dao.list(c,"SELECT c.*,u.name owner,l.name category FROM clothing c JOIN users u ON c.user_id=u.id JOIN labels l ON l.id=c.category_id ORDER BY c.id DESC"));
            data.put("allFeedback",Dao.list(c,"SELECT f.*,u.name owner FROM feedback f JOIN users u ON f.user_id=u.id ORDER BY f.id DESC"));
            data.put("reports",Dao.list(c,"SELECT r.*,c.name clothing_name,c.image,u.name owner FROM reports r JOIN clothing c ON c.id=r.clothing_id JOIN users u ON u.id=r.user_id ORDER BY r.id DESC"));
            data.put("activity",Dao.list(c,"SELECT a.*,u.name owner FROM activity a LEFT JOIN users u ON u.id=a.user_id ORDER BY a.id DESC LIMIT 30"));
            data.put("stats",Dao.one(c,"SELECT (SELECT COUNT(*) FROM users WHERE role='CLIENT') users,(SELECT COUNT(*) FROM users WHERE role='CLIENT' AND active=TRUE) active_users,(SELECT COUNT(*) FROM clothing) clothing,(SELECT COUNT(*) FROM outfits) outfits,(SELECT COUNT(*) FROM feedback WHERE status='Pending') pending_feedback"));
            data.put("categoryStats",Dao.list(c,"SELECT l.name,COUNT(c.id) total FROM labels l LEFT JOIN clothing c ON c.category_id=l.id WHERE l.kind='category' GROUP BY l.id,l.name ORDER BY total DESC"));
            data.put("seasonStats",Dao.list(c,"SELECT l.name,COUNT(c.id) total FROM labels l LEFT JOIN clothing c ON c.season_id=l.id WHERE l.kind='season' GROUP BY l.id,l.name ORDER BY total DESC"));
            var growth=Dao.list(c,"SELECT signup_date,COUNT(*) total FROM (SELECT CAST(created_at AS DATE) signup_date FROM users WHERE role='CLIENT') registrations GROUP BY signup_date ORDER BY signup_date");
            for(var entry:growth)entry.put("day",entry.remove("signup_date"));
            data.put("growth",growth);
        }
        return data;
    }
    public static Object mutate(Connection c,User u,String action,Map<String,String> p)throws Exception{
        if(action.startsWith("admin/")&&!u.role().equals("ADMIN"))throw new Problem(403,"Administrator access required.");
        long id=number(p,"id");
        switch(action){
            case "clothing/save" -> {
                if(id>0)own(c,"clothing",id,u);
                String name=text(p,"name",100),color=text(p,"color",40),notes=optional(p,"notes",1000),image=optional(p,"image",200);
                String caption=optional(p,"caption",180),sticker=optional(p,"sticker",20);
                require(Set.of("","favorite","dreamy","party","everyday","new","bloom").contains(sticker),"Choose a valid sticker.");
                long category=number(p,"category_id"),season=number(p,"season_id");label(c,category,"category");label(c,season,"season");
                require(validImage(c,u,image),"Invalid image. Please upload it again.");
                if(id==0)id=Dao.insert(c,"INSERT INTO clothing(user_id,name,category_id,season_id,color,notes,image,caption,sticker) VALUES(?,?,?,?,?,?,?,?,?)",u.id(),name,category,season,color,notes,image,caption,sticker);
                else Dao.update(c,"UPDATE clothing SET name=?,category_id=?,season_id=?,color=?,notes=?,image=?,caption=?,sticker=? WHERE id=? AND user_id=?",name,category,season,color,notes,image,caption,sticker,id,u.id());
            }
            case "clothing/laundry" -> {own(c,"clothing",id,u);Dao.update(c,"UPDATE clothing SET laundry=NOT laundry WHERE id=? AND user_id=?",id,u.id());}
            case "clothing/delete" -> {own(c,"clothing",id,u);require(Dao.one(c,"SELECT outfit_id FROM outfit_items WHERE clothing_id=? LIMIT 1",id)==null,"This piece belongs to an outfit. Edit or delete that outfit first.");Dao.update(c,"DELETE FROM clothing WHERE id=? AND user_id=?",id,u.id());}
            case "outfit/save" -> {
                if(id>0)own(c,"outfits",id,u);
                String name=text(p,"name",100);long occasion=number(p,"occasion_id"),season=number(p,"season_id");label(c,occasion,"occasion");label(c,season,"season");
                Set<Long> items=new LinkedHashSet<>();try{for(String s:text(p,"items",1000).split(","))items.add(Long.parseLong(s));}catch(NumberFormatException e){throw new Problem(400,"Choose valid clothing items.");}
                require(items.size()>=2&&items.size()<=12,"Select between 2 and 12 pieces for your outfit.");
                for(long item:items){var row=own(c,"clothing",item,u);require(!Boolean.TRUE.equals(row.get("laundry")),"An item is in laundry. Mark it available before saving this look.");}
                if(id==0)id=Dao.insert(c,"INSERT INTO outfits(user_id,name,occasion_id,season_id) VALUES(?,?,?,?)",u.id(),name,occasion,season);
                else {Dao.update(c,"UPDATE outfits SET name=?,occasion_id=?,season_id=? WHERE id=? AND user_id=?",name,occasion,season,id,u.id());Dao.update(c,"DELETE FROM outfit_items WHERE outfit_id=?",id);}
                for(long item:items)Dao.insert(c,"INSERT INTO outfit_items VALUES(?,?)",id,item);
            }
            case "outfit/favorite" -> {own(c,"outfits",id,u);Dao.update(c,"UPDATE outfits SET favorite=NOT favorite WHERE id=? AND user_id=?",id,u.id());}
            case "outfit/delete" -> {own(c,"outfits",id,u);Dao.update(c,"DELETE FROM outfits WHERE id=? AND user_id=?",id,u.id());}
            case "plan/save" -> {
                long outfit=number(p,"outfit_id");own(c,"outfits",outfit,u);
                require(Dao.one(c,"SELECT c.id FROM clothing c JOIN outfit_items oi ON oi.clothing_id=c.id WHERE oi.outfit_id=? AND c.laundry=TRUE LIMIT 1",outfit)==null,"This outfit has items in laundry.");
                LocalDate date;try{date=LocalDate.parse(text(p,"plan_date",10));}catch(java.time.DateTimeException e){throw new Problem(400,"Choose a valid date.");}
                require(!date.isBefore(LocalDate.now()),"Choose today or a future date.");
                String notes=optional(p,"notes",400);
                var existing=Dao.one(c,"SELECT id FROM plans WHERE user_id=? AND plan_date=?",u.id(),date);
                if(existing==null)Dao.insert(c,"INSERT INTO plans(user_id,outfit_id,plan_date,notes) VALUES(?,?,?,?)",u.id(),outfit,date,notes);
                else Dao.update(c,"UPDATE plans SET outfit_id=?,notes=? WHERE id=?",outfit,notes,existing.get("id"));
            }
            case "plan/delete" -> {own(c,"plans",id,u);Dao.update(c,"DELETE FROM plans WHERE id=? AND user_id=?",id,u.id());}
            case "feedback/save" -> Dao.insert(c,"INSERT INTO feedback(user_id,subject,message) VALUES(?,?,?)",u.id(),text(p,"subject",100),text(p,"message",2000));
            case "report/save" -> {own(c,"clothing",number(p,"clothing_id"),u);Dao.insert(c,"INSERT INTO reports(user_id,clothing_id,reason) VALUES(?,?,?)",u.id(),number(p,"clothing_id"),text(p,"reason",1000));}
            case "profile/save" -> Dao.update(c,"UPDATE users SET name=?,email=? WHERE id=?",text(p,"name",80),email(p),u.id());
            case "profile/password" -> {var row=Dao.one(c,"SELECT password_hash FROM users WHERE id=?",u.id());require(Passwords.verify(p.getOrDefault("current_password",""),(String)row.get("password_hash")),"Current password is incorrect.");Dao.update(c,"UPDATE users SET password_hash=? WHERE id=?",Passwords.hash(password(p)),u.id());}
            case "admin/user/toggle", "admin/user/delete" -> {
                var target=Dao.one(c,"SELECT role FROM users WHERE id=?",id);require(target!=null,"User not found.");require(!"ADMIN".equals(target.get("role")),"Admin accounts cannot be disabled or deleted here.");
                if(action.endsWith("toggle"))Dao.update(c,"UPDATE users SET active=NOT active WHERE id=?",id);else Dao.update(c,"DELETE FROM users WHERE id=?",id);
            }
            case "admin/label/save" -> {String kind=text(p,"kind",20),name=text(p,"name",60);require(Set.of("category","season","occasion").contains(kind),"Invalid label type.");if(id==0)Dao.insert(c,"INSERT INTO labels(kind,name) VALUES(?,?)",kind,name);else {require(Dao.one(c,"SELECT id FROM labels WHERE id=? AND kind=?",id,kind)!=null,"Label not found.");Dao.update(c,"UPDATE labels SET name=? WHERE id=?",name,id);}}
            case "admin/label/delete" -> Dao.update(c,"DELETE FROM labels WHERE id=?",id);
            case "admin/feedback/update" -> {String status=text(p,"status",20);require(Set.of("Pending","Reviewed","Resolved").contains(status),"Invalid feedback status.");Dao.update(c,"UPDATE feedback SET status=?,response=? WHERE id=?",status,optional(p,"response",2000),id);}
            case "admin/announcement/save" -> {String title=text(p,"title",100),body=text(p,"body",1000);if(id==0)Dao.insert(c,"INSERT INTO announcements(title,body) VALUES(?,?)",title,body);else Dao.update(c,"UPDATE announcements SET title=?,body=? WHERE id=?",title,body,id);}
            case "admin/announcement/delete" -> Dao.update(c,"DELETE FROM announcements WHERE id=?",id);
            case "admin/rule/save" -> {long season=number(p,"season_id"),occasion=number(p,"occasion_id"),category=number(p,"category_id");label(c,season,"season");label(c,occasion,"occasion");label(c,category,"category");String tip=text(p,"tip",300);if(id==0)Dao.insert(c,"INSERT INTO rules(season_id,occasion_id,category_id,tip) VALUES(?,?,?,?)",season,occasion,category,tip);else Dao.update(c,"UPDATE rules SET season_id=?,occasion_id=?,category_id=?,tip=? WHERE id=?",season,occasion,category,tip,id);}
            case "admin/rule/delete" -> Dao.update(c,"DELETE FROM rules WHERE id=?",id);
            case "admin/banner/save" -> Dao.update(c,"UPDATE settings SET setting_value=? WHERE setting_key='banner'",text(p,"banner",300));
            case "admin/catalog/save" -> {
                String name=text(p,"name",100),color=text(p,"color",40),image=text(p,"image",200),caption=optional(p,"caption",180),sticker=optional(p,"sticker",20);
                require(Set.of("","favorite","dreamy","party","everyday","new","bloom").contains(sticker),"Choose a valid sticker.");
                require(validImage(c,u,image),"Choose a studio photo or upload a clothing picture.");
                long category=number(p,"category_id"),season=number(p,"season_id");label(c,category,"category");label(c,season,"season");
                if(id==0)id=Dao.insert(c,"INSERT INTO catalog(name,category_id,season_id,color,image,caption,sticker) VALUES(?,?,?,?,?,?,?)",name,category,season,color,image,caption,sticker);
                else {require(Dao.one(c,"SELECT id FROM catalog WHERE id=?",id)!=null,"Collection piece not found.");Dao.update(c,"UPDATE catalog SET name=?,category_id=?,season_id=?,color=?,image=?,caption=?,sticker=? WHERE id=?",name,category,season,color,image,caption,sticker,id);}
            }
            case "admin/catalog/delete" -> Dao.update(c,"DELETE FROM catalog WHERE id=?",id);
            case "admin/report/resolve" -> Dao.update(c,"UPDATE reports SET status='Resolved' WHERE id=?",id);
            case "admin/content/delete" -> {Dao.update(c,"DELETE FROM clothing WHERE id=?",id);Dao.update(c,"DELETE FROM outfits WHERE NOT EXISTS (SELECT 1 FROM outfit_items oi WHERE oi.outfit_id=outfits.id)");}
            default -> throw new Problem(404,"Action not found.");
        }
        Dao.insert(c,"INSERT INTO activity(user_id,description) VALUES(?,?)",u.id(),action.replace('/',' ') + (id>0?" #"+id:""));
        return Map.of("ok",true,"id",id);
    }
    private static boolean validImage(Connection c,User u,String image)throws SQLException{
        return image.isEmpty()||image.matches("/assets/(blouse|jeans|dress|shoes|bag|necklace|cardigan|heels)\\.svg")||image.matches("/assets/photos/(lilac-dress|rose-dress|floral-dress)\\.png")||image.matches("/api/image/"+u.id()+"-[a-f0-9-]+\\.png")||Dao.one(c,"SELECT id FROM catalog WHERE image=? LIMIT 1",image)!=null||Dao.one(c,"SELECT id FROM clothing WHERE user_id=? AND image=? LIMIT 1",u.id(),image)!=null;
    }
}
