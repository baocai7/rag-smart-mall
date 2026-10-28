package com.example.smartmall.search.infrastructure;

import com.example.smartmall.search.domain.ProductIndexRoute;
import com.example.smartmall.search.domain.ProductIndexRoutingRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcProductIndexRoutingRepository implements ProductIndexRoutingRepository {
    private final JdbcTemplate jdbc;
    public JdbcProductIndexRoutingRepository(JdbcTemplate jdbc){this.jdbc=jdbc;}
    @Override public Optional<ProductIndexRoute> find(String namespace){
        return jdbc.query("""
                SELECT s.active_generation,s.embedding_dimensions,s.revision,s.building_job_id,
                       j.target_generation,j.namespace AS job_namespace,j.status
                FROM ops_product_index_state s LEFT JOIN ops_product_index_rebuild j ON j.id=s.building_job_id
                WHERE s.namespace=?
                """,(r,n)->{
                    Long job=r.getObject("building_job_id",Long.class);Integer generation=null;
                    if(job!=null){
                        if(!namespace.equals(r.getString("job_namespace")) || !java.util.Set.of("PENDING","BUILDING","READY","PUBLISHING").contains(r.getString("status")))throw new IllegalStateException("Product index routing state is inconsistent.");
                        generation=r.getInt("target_generation");
                    }
                    return new ProductIndexRoute(r.getInt("active_generation"),r.getInt("embedding_dimensions"),generation,job,r.getLong("revision"));
                },namespace).stream().findFirst();
    }
    @Override public boolean abandonUnpublishedBuilding(String namespace,long jobId,LocalDateTime now){
        return jdbc.update("""
                UPDATE ops_product_index_state s JOIN ops_product_index_rebuild j ON j.id=s.building_job_id
                SET j.status='FAILED',j.error_code='BUILDING_INDEX_UNAVAILABLE',j.finished_at=?,j.updated_at=?,
                    j.lease_owner=NULL,j.lease_token=NULL,j.lease_until=NULL,j.heartbeat_at=NULL,
                    s.building_job_id=NULL,s.revision=s.revision+1,s.updated_at=?
                WHERE s.namespace=? AND j.namespace=? AND j.id=? AND j.status IN ('PENDING','BUILDING','READY')
                """,now,now,now,namespace,namespace,jobId)>0;
    }
}
