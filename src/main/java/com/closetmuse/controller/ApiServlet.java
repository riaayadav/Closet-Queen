package com.closetmuse.controller;

import com.closetmuse.dao.*;
import com.closetmuse.model.User;
import com.closetmuse.service.*;
import com.closetmuse.service.StudioService.Problem;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.*;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import javax.imageio.ImageIO;

public final class ApiServlet extends HttpServlet {
    private final ObjectMapper json=new ObjectMapper();
    private final Map<String,long[]> attempts=new java.util.concurrent.ConcurrentHashMap<>();
    private static final String PUBLIC_USER="SELECT id,name,email,role,active FROM users WHERE id=?";
    @Override protected void service(HttpServletRequest req,HttpServletResponse res) throws java.io.IOException {
        req.setCharacterEncoding("UTF-8");res.setCharacterEncoding("UTF-8");res.setContentType("application/json");
        res.setHeader("Cache-Control","no-store");res.setHeader("X-Content-Type-Options","nosniff");
        res.setHeader("Content-Security-Policy","default-src 'none'; frame-ancestors 'none'");
        String path=Optional.ofNullable(req.getPathInfo()).orElse("/");
        try(var c=Database.connect()) {
            var session=req.getSession(true);
            if(session.getAttribute("csrf")==null)session.setAttribute("csrf",UUID.randomUUID().toString());
            if(req.getMethod().equals("GET")&&path.equals("/session")){
                Object user=null;if(session.getAttribute("uid")!=null){var row=Dao.one(c,PUBLIC_USER,session.getAttribute("uid"));if(row!=null&&Boolean.TRUE.equals(row.get("active")))user=User.from(row);}
                var result=new LinkedHashMap<String,Object>();result.put("user",user);result.put("csrf",session.getAttribute("csrf"));send(res,result);return;
            }
            if(!req.getMethod().equals("GET")&&!req.getMethod().equals("POST"))throw new Problem(405,"Method not allowed.");
            if(req.getMethod().equals("POST")&&!Objects.equals(session.getAttribute("csrf"),req.getHeader("X-CSRF-Token")))throw new Problem(403,"Your session expired. Refresh this page and try again.");
            Map<String,String> p=new HashMap<>();
            if(req.getContentLengthLong()>6*1024*1024)throw new Problem(413,"Upload limit is 5 MB.");
            req.getParameterMap().forEach((k,v)->p.put(k,v[0]));
            if(req.getMethod().equals("POST")&&(path.equals("/login")||path.equals("/register"))){
                String key=req.getRemoteAddr();long now=System.currentTimeMillis();var tries=attempts.compute(key,(k,v)->v==null||now-v[1]>60000?new long[]{1,now}:new long[]{v[0]+1,v[1]});if(tries[0]>20)throw new Problem(429,"Too many attempts. Try again in a minute.");
                String email=StudioService.email(p);Map<String,Object> row;
                if(path.equals("/register")){
                    long id=Dao.insert(c,"INSERT INTO users(name,email,password_hash,role) VALUES(?,?,?,'CLIENT')",StudioService.text(p,"name",80),email,Passwords.hash(StudioService.password(p)));
                    row=Dao.one(c,PUBLIC_USER,id);
                }else{
                    row=Dao.one(c,"SELECT * FROM users WHERE email=?",email);
                    if(row==null||!Passwords.verify(p.getOrDefault("password",""),(String)row.get("password_hash")))throw new Problem(401,"Email or password is incorrect.");
                    if(!Boolean.TRUE.equals(row.get("active")))throw new Problem(403,"Your account is inactive. Contact the administrator.");
                }
                req.changeSessionId();session.setAttribute("uid",row.get("id"));session.setAttribute("csrf",UUID.randomUUID().toString());send(res,Map.of("user",User.from(row),"csrf",session.getAttribute("csrf")));return;
            }
            var row=session.getAttribute("uid")==null?null:Dao.one(c,PUBLIC_USER,session.getAttribute("uid"));
            if(row==null||!Boolean.TRUE.equals(row.get("active")))throw new Problem(401,"Please sign in to continue.");
            User user=User.from(row);
            if(req.getMethod().equals("GET")){
                if(path.equals("/state")){send(res,StudioService.snapshot(c,user));return;}
                if(path.startsWith("/image/")){
                    String file=path.substring(7);if(!file.matches("[0-9]+-[a-f0-9-]+\\.png"))throw new Problem(404,"Image not found.");
                    if(!user.role().equals("ADMIN")&&!file.startsWith(user.id()+"-")&&Dao.one(c,"SELECT id FROM catalog WHERE image=? LIMIT 1","/api/image/"+file)==null&&Dao.one(c,"SELECT id FROM clothing WHERE user_id=? AND image=? LIMIT 1",user.id(),"/api/image/"+file)==null)throw new Problem(403,"This image is private.");
                    Path target=Path.of("data/uploads",file);if(!Files.exists(target))throw new Problem(404,"Image not found.");res.setContentType("image/png");Files.copy(target,res.getOutputStream());return;
                }
                throw new Problem(404,"Page not found.");
            }
            if(path.equals("/logout")){session.invalidate();send(res,Map.of("ok",true));return;}
            if(path.equals("/upload")){
                var part=req.getPart("image");if(part==null||part.getSize()==0||part.getSize()>5*1024*1024)throw new Problem(400,"Choose a PNG or JPEG image up to 5 MB.");
                try(var in=ImageIO.createImageInputStream(part.getInputStream())){
                    var readers=ImageIO.getImageReaders(in);if(!readers.hasNext())throw new Problem(400,"Only valid PNG and JPEG images are supported.");
                    var reader=readers.next();try{reader.setInput(in);String format=reader.getFormatName();if(!Set.of("png","jpeg","jpg").contains(format.toLowerCase(Locale.ROOT)))throw new Problem(400,"Only PNG and JPEG images are supported.");
                        if((long)reader.getWidth(0)*reader.getHeight(0)>16000000)throw new Problem(400,"Image dimensions are too large (maximum 16 megapixels).");
                        var image=reader.read(0);String file=user.id()+"-"+UUID.randomUUID()+".png";ImageIO.write(image,"png",Path.of("data/uploads",file).toFile());send(res,Map.of("image","/api/image/"+file));return;
                    }finally{reader.dispose();}
                }
            }
            c.setAutoCommit(false);
            try{Object result=StudioService.mutate(c,user,path.substring(1),p);c.commit();send(res,result);}catch(Exception e){c.rollback();throw e;}
        }catch(Problem e){res.setStatus(e.status);send(res,Map.of("error",e.getMessage()));}
        catch(SQLException e){String state=Optional.ofNullable(e.getSQLState()).orElse("");res.setStatus(state.startsWith("23")?409:500);if(!state.startsWith("23"))e.printStackTrace();send(res,Map.of("error",state.startsWith("23")?"That value already exists, or this record is still in use. Update its related records first.":"The database could not complete this request. Please try again."));}
        catch(IllegalStateException e){res.setStatus(413);send(res,Map.of("error","The request is too large. Images must be under 5 MB."));}
        catch(Exception e){e.printStackTrace();res.setStatus(500);send(res,Map.of("error","We could not complete that request. Please try again."));}
    }
    private void send(HttpServletResponse res,Object value)throws java.io.IOException{json.writeValue(res.getWriter(),value);}
}
