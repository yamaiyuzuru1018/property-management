package demo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@SpringBootApplication @RestController @RequestMapping("/api")
public class PropertyApplication {
 private static final Map<String,List<String>> FIELDS=Map.of(
  "owners",List.of("name","phone","identity_no"),
  "housing_units",List.of("building","unit_no","area","owner_id"),
  "charges",List.of("owner_id","unit_id","item","amount","due_on"),
  "repairs",List.of("owner_id","unit_id","content"),
  "suggestions",List.of("owner_id","title","content"),
  "visitors",List.of("visitor_name","phone","unit_id","visit_on","purpose"),
  "parking_spaces",List.of("code","location","monthly_fee"),
  "community_affairs",List.of("title","category","content","organizer","event_date")
 );
 private final JdbcTemplate db;
 public PropertyApplication(JdbcTemplate db){this.db=db;}
 public static void main(String[] args){SpringApplication.run(PropertyApplication.class,args);}

 @GetMapping("/{module}") List<Map<String,Object>> list(@PathVariable String module){fields(module);return db.queryForList("SELECT * FROM "+module+" ORDER BY id DESC");}
 @PostMapping("/{module}") @ResponseStatus(HttpStatus.CREATED) void create(@PathVariable String module,@RequestBody Map<String,Object> in){List<String> cols=fields(module);List<Object> vals=values(module,cols,in);verify(module,cols,vals);String marks=String.join(",",Collections.nCopies(cols.size(),"?"));db.update("INSERT INTO "+module+" ("+String.join(",",cols)+") VALUES ("+marks+")",vals.toArray());}
 @PutMapping("/{module}/{id}") void edit(@PathVariable String module,@PathVariable long id,@RequestBody Map<String,Object> in){List<String> cols=fields(module);List<Object> vals=values(module,cols,in);verify(module,cols,vals);vals.add(id);String set=String.join(",",cols.stream().map(c->c+"=?").toList());changed(db.update("UPDATE "+module+" SET "+set+" WHERE id=? AND "+editableGuard(module),vals.toArray()),module,id);}
 @DeleteMapping("/{module}/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) void remove(@PathVariable String module,@PathVariable long id){fields(module);changed(db.update("DELETE FROM "+module+" WHERE id=? AND "+editableGuard(module),id),module,id);}

 @PostMapping("/charges/{id}/pay") @Transactional void pay(@PathVariable long id){changed(db.update("UPDATE charges SET status='PAID',paid_at=CURRENT_TIMESTAMP WHERE id=? AND status='UNPAID'",id),"charges",id);}
 @PostMapping("/repairs/{id}/accept") void acceptRepair(@PathVariable long id){changed(db.update("UPDATE repairs SET status='ACCEPTED' WHERE id=? AND status='PENDING'",id),"repairs",id);}
 record Finish(String staff,String result){}
 @PostMapping("/repairs/{id}/finish") void finishRepair(@PathVariable long id,@RequestBody Finish in){changed(db.update("UPDATE repairs SET status='COMPLETED',staff=?,result=? WHERE id=? AND status='ACCEPTED'",text(in.staff(),80),text(in.result(),1500),id),"repairs",id);}
 record Reply(String reply){}
 @PostMapping("/suggestions/{id}/reply") void reply(@PathVariable long id,@RequestBody Reply in){changed(db.update("UPDATE suggestions SET status='REPLIED',reply=? WHERE id=? AND status='OPEN'",text(in.reply(),1500),id),"suggestions",id);}
 @PostMapping("/visitors/{id}/review") void review(@PathVariable long id,@RequestBody Map<String,String> in){String status=in.get("status");if(!List.of("APPROVED","REJECTED").contains(status))throw error(HttpStatus.BAD_REQUEST,"访客审核状态无效");changed(db.update("UPDATE visitors SET status=? WHERE id=? AND status='PENDING'",status,id),"visitors",id);}
 @PostMapping("/visitors/{id}/complete") void completeVisit(@PathVariable long id){changed(db.update("UPDATE visitors SET status='COMPLETED' WHERE id=? AND status='APPROVED'",id),"visitors",id);}
 record Owner(long owner_id){}
 @PostMapping("/parking_spaces/{id}/assign") void assign(@PathVariable long id,@RequestBody Owner in){long owner=identifier(in.owner_id());exists("owners",owner);changed(db.update("UPDATE parking_spaces SET owner_id=?,status='ASSIGNED' WHERE id=? AND status='AVAILABLE'",owner,id),"parking_spaces",id);}
 @PostMapping("/parking_spaces/{id}/release") void release(@PathVariable long id){changed(db.update("UPDATE parking_spaces SET owner_id=NULL,status='AVAILABLE' WHERE id=? AND status='ASSIGNED'",id),"parking_spaces",id);}
 @PostMapping("/housing_units/{id}/assign") void assignUnit(@PathVariable long id,@RequestBody Owner in){long owner=identifier(in.owner_id());exists("owners",owner);changed(db.update("UPDATE housing_units SET owner_id=? WHERE id=?",owner,id),"housing_units",id);}
 @PostMapping("/housing_units/{id}/vacate") void vacateUnit(@PathVariable long id){changed(db.update("UPDATE housing_units SET owner_id=NULL WHERE id=? AND owner_id IS NOT NULL",id),"housing_units",id);}

 private List<String> fields(String module){List<String> cols=FIELDS.get(module);if(cols==null)throw error(HttpStatus.NOT_FOUND,"模块不存在");return cols;}
 private String editableGuard(String module){return switch(module){case "charges"->"status='UNPAID'";case "repairs"->"status='PENDING'";case "suggestions"->"status='OPEN'";case "visitors"->"status='PENDING'";default->"1=1";};}
 private List<Object> values(String module,List<String> cols,Map<String,Object> in){List<Object> result=new ArrayList<>();for(String c:cols){Object value=in.get(c);if(module.equals("housing_units")&&c.equals("owner_id")&&(value==null||String.valueOf(value).isBlank())){result.add(null);continue;}result.add(switch(c){case "owner_id","unit_id"->identifier(value);case "area","amount","monthly_fee"->money(value,c.equals("area"));case "due_on","visit_on","event_date"->date(value);case "name","visitor_name","organizer"->text(value,80);case "phone","identity_no","unit_no","building","code"->text(value,80);case "title"->text(value,150);case "item","category"->text(value,100);case "location"->text(value,150);default->text(value,1500);});}return result;}
 private void verify(String module,List<String> cols,List<Object> vals){for(int i=0;i<cols.size();i++){String c=cols.get(i);String table=c.equals("owner_id")?"owners":c.equals("unit_id")?"housing_units":null;if(table!=null&&vals.get(i)!=null)exists(table,((Number)vals.get(i)).longValue());}if(module.equals("charges")||module.equals("repairs")){long owner=((Number)vals.get(0)).longValue(),unit=((Number)vals.get(1)).longValue();if(db.queryForList("SELECT id FROM housing_units WHERE id=? AND owner_id=?",unit,owner).isEmpty())throw error(HttpStatus.CONFLICT,"业主与住房关联不匹配");}}
 private BigDecimal money(Object value,boolean positive){try{BigDecimal n=new BigDecimal(String.valueOf(value));if((positive?n.signum()>0:n.signum()>=0)&&n.scale()<=2)return n;}catch(Exception ignored){}throw error(HttpStatus.BAD_REQUEST,"金额或面积应为有效的正数，最多两位小数");}
 private long identifier(Object value){try{long n=Long.parseLong(String.valueOf(value));if(n>0)return n;}catch(Exception ignored){}throw error(HttpStatus.BAD_REQUEST,"请选择有效关联记录");}
 private LocalDate date(Object value){try{return LocalDate.parse(String.valueOf(value));}catch(DateTimeParseException ignored){}throw error(HttpStatus.BAD_REQUEST,"日期格式无效");}
 private String text(Object value,int max){if(value instanceof String s&&!s.isBlank()&&s.strip().length()<=max)return s.strip();throw error(HttpStatus.BAD_REQUEST,"必填文本为空或长度超限");}
 private void exists(String table,long id){if(db.queryForList("SELECT id FROM "+table+" WHERE id=?",id).isEmpty())throw error(HttpStatus.BAD_REQUEST,"关联记录不存在");}
 private void changed(int n,String table,long id){if(n>0)return;if(db.queryForList("SELECT id FROM "+table+" WHERE id=?",id).isEmpty())throw error(HttpStatus.NOT_FOUND,"记录不存在");throw error(HttpStatus.CONFLICT,"记录状态已改变或不允许此操作");}
 private ResponseStatusException error(HttpStatus status,String message){return new ResponseStatusException(status,message);}
 @ExceptionHandler(ResponseStatusException.class) ResponseEntity<Map<String,String>> problem(ResponseStatusException e){return ResponseEntity.status(e.getStatusCode()).body(Map.of("error",e.getReason()));}
 @ExceptionHandler(DataIntegrityViolationException.class) @ResponseStatus(HttpStatus.CONFLICT) Map<String,String> conflict(){return Map.of("error","编号重复、关联记录不存在，或记录仍被引用");}
}
