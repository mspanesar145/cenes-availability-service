package com.cenes.availability.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.sql.Timestamp;
import java.util.*;

@Component
public class CalendarSnapshotConsumer {
    private final JdbcTemplate db;
    private final ObjectMapper mapper;
    public CalendarSnapshotConsumer(JdbcTemplate db,ObjectMapper mapper){this.db=db;this.mapper=mapper;}
    public record Block(String id,String startTime,String endTime) {}
    public record Snapshot(UUID userId,UUID accountId,String provider,long revision,List<Block> blocks) {}
    @KafkaListener(topics="calendar.availability.snapshot.v1")
    @Transactional
    public void consume(String message) throws Exception {
        Snapshot s=mapper.readValue(message,Snapshot.class);
        if(s.userId()==null || s.accountId()==null || !"GOOGLE".equals(s.provider()) || s.revision()<=0 || s.blocks()==null) throw new IllegalArgumentException("Invalid calendar snapshot");
        String prefix="gs:"+s.accountId()+":";
        Set<String> ids=new HashSet<>();
        for(Block b:s.blocks()) {
            if(b==null || b.id()==null || !b.id().startsWith(prefix) || !b.id().substring(prefix.length()).matches("[0-9a-f]{64}") || !ids.add(b.id()) || !Instant.parse(b.endTime()).isAfter(Instant.parse(b.startTime()))) throw new IllegalArgumentException("Invalid calendar block");
        }
        int changed=db.update("INSERT INTO calendar_snapshot_state(account_id,user_id,revision) VALUES (?,?,?) ON CONFLICT(account_id) DO UPDATE SET revision=excluded.revision WHERE calendar_snapshot_state.user_id=excluded.user_id AND calendar_snapshot_state.revision<excluded.revision",s.accountId(),s.userId(),s.revision());
        if(changed==0)return;
        db.update("DELETE FROM availability_blocks WHERE user_id=? AND source_type='GOOGLE' AND source_id LIKE ?",s.userId(),prefix+"%");
        for(Block b:s.blocks()) db.update("INSERT INTO availability_blocks(id,user_id,source_type,source_id,start_time,end_time) VALUES (?,?,'GOOGLE',?,?,?)",UUID.randomUUID(),s.userId(),b.id(),Timestamp.from(Instant.parse(b.startTime())),Timestamp.from(Instant.parse(b.endTime())));
    }
}
