package io.github.rayalways.campuseventsignup.web;

import io.github.rayalways.campuseventsignup.activity.*;
import io.github.rayalways.campuseventsignup.identity.User;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
public class ExitRequestController {
    private final ExitRequestService service;
    private final ExitRequestReader reader;
    public ExitRequestController(ExitRequestService service,ExitRequestReader reader){this.service=service;this.reader=reader;}
    @PostMapping("/api/activities/{id}/registrations/{attempt}/exit-requests")
    ResponseEntity<?> submit(@PathVariable String id,@PathVariable String attempt,@RequestHeader(value="Idempotency-Key",required=false)String key,
            @RequestBody Map<String,Object> body,Authentication auth,HttpServletRequest request){
        return change(id,attempt,key,body,auth,request,true);
    }
    @PostMapping("/api/activities/{id}/exit-requests/{exitRequest}/withdraw")
    ResponseEntity<?> withdraw(@PathVariable String id,@PathVariable String exitRequest,@RequestHeader(value="Idempotency-Key",required=false)String key,
            @RequestBody Map<String,Object> body,Authentication auth,HttpServletRequest request){
        return change(id,exitRequest,key,body,auth,request,false);
    }
    private ResponseEntity<?> change(String id,String target,String key,Map<String,Object> body,Authentication auth,HttpServletRequest request,boolean create){
        strict(request);
        var result=service.change(((User)auth.getPrincipal()).userId(),id,target,key,body,create);
        var response=ResponseEntity.status(result.status()).header("Cache-Control","no-store");
        if(result.replayed())response.header("Idempotency-Replayed","true");
        return response.body(Responses.success(result.data(),request));
    }
    @GetMapping("/api/activities/{id}/exit-requests")
    ResponseEntity<?> read(@PathVariable String id,Authentication auth,HttpServletRequest request){
        strict(request);return ResponseEntity.ok().header("Cache-Control","no-store").body(Responses.success(reader.owned(((User)auth.getPrincipal()).userId(),id),request));
    }
    private static void strict(HttpServletRequest request){
        if(!request.getParameterMap().isEmpty())throw DraftFields.invalid(Map.of("request","退出申请不接受身份或其他查询参数"));
    }
}
