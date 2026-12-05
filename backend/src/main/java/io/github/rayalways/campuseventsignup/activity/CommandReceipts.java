package io.github.rayalways.campuseventsignup.activity;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Repository
public class CommandReceipts {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    public record Receipt(String digest, int status, Map<String,Object> data) { }
    public CommandReceipts(JdbcTemplate jdbc, ObjectMapper json) { this.jdbc=jdbc; this.json=json; }
    public Optional<Receipt> find(String actor, String key) {
        return jdbc.query("SELECT request_digest,http_status,response_data FROM command_receipts WHERE actor_id=? AND command_key=?",
            (r,n) -> new Receipt(r.getString(1),r.getInt(2),json.readValue(r.getString(3),new TypeReference<Map<String,Object>>() {})),
            actor,key).stream().findFirst();
    }
    public void insert(String actor, String key, String digest, String target, int status, Map<String,Object> data) {
        jdbc.update("INSERT INTO command_receipts(actor_id,command_key,request_digest,target_id,http_status,response_data) VALUES (?,?,?,?,?,?)",
            actor,key,digest,target,status,json.writeValueAsString(data));
    }
}
