package io.github.rayalways.campuseventsignup.web;

import io.github.rayalways.campuseventsignup.activity.*;
import io.github.rayalways.campuseventsignup.identity.User;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
public class ExitRequestReviewController {
    private final ExitRequestReviewService service;
    public ExitRequestReviewController(ExitRequestReviewService service){this.service=service;}
    @PostMapping("/api/activities/{id}/exit-requests/{exitRequest}/approve")
    ResponseEntity<?> approve(@PathVariable String id,@PathVariable String exitRequest,@RequestHeader(value="Idempotency-Key",required=false)String key,
            @RequestBody Map<String,Object> body,Authentication auth,HttpServletRequest request){return change(id,exitRequest,key,body,auth,request,true);}
    @PostMapping("/api/activities/{id}/exit-requests/{exitRequest}/reject")
    ResponseEntity<?> reject(@PathVariable String id,@PathVariable String exitRequest,@RequestHeader(value="Idempotency-Key",required=false)String key,
            @RequestBody Map<String,Object> body,Authentication auth,HttpServletRequest request){return change(id,exitRequest,key,body,auth,request,false);}
    private ResponseEntity<?> change(String id,String target,String key,Map<String,Object> body,Authentication auth,HttpServletRequest request,boolean approve){
        if(!request.getParameterMap().isEmpty())throw DraftFields.invalid(Map.of("request","退出审核不接受查询参数"));
        var result=service.review(((User)auth.getPrincipal()).userId(),id,target,key,body,approve);
        var response=ResponseEntity.status(result.status()).header("Cache-Control","no-store");
        if(result.replayed())response.header("Idempotency-Replayed","true");
        return response.body(Responses.success(result.data(),request));
    }
}
