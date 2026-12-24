package com.tomato.config;

import com.tomato.entity.RiderAssignment;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.MongoTransactionManager;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.convert.MongoConverter;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.data.mongodb.core.index.PartialIndexFilter;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.gridfs.GridFsTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Configuration
public class MongoConfig
{
    private static final Logger log = LoggerFactory.getLogger(MongoConfig.class);

    private final MongoTemplate mongoTemplate;
    private final AppProperties appProperties;

    public MongoConfig(MongoTemplate mongoTemplate, AppProperties appProperties)
    {
        this.mongoTemplate = mongoTemplate;
        this.appProperties = appProperties;
    }

    @Bean
    public MongoTransactionManager transactionManager(MongoDatabaseFactory dbFactory)
    {
        return new MongoTransactionManager(dbFactory);
    }

    @Bean
    public TransactionTemplate transactionTemplate(PlatformTransactionManager transactionManager)
    {
        return new TransactionTemplate(transactionManager);
    }

    @Bean
    public GridFsTemplate avatarGridFsTemplate(MongoDatabaseFactory dbFactory, MongoConverter converter)
    {
        String bucket = appProperties.getAvatar().getGridfsBucket();
        if (bucket == null || bucket.isBlank())
        {
            bucket = "avatars";
        }
        return new GridFsTemplate(dbFactory, converter, bucket);
    }

    /**
     * Ensures the partial unique index that enforces at most one ACTIVE rider assignment
     * per order at the MongoDB database level.
     */
    @EventListener(ApplicationReadyEvent.class)
    public void ensureCustomIndexes()
    {
        try
        {
            IndexOperations assignmentIndexes = mongoTemplate.indexOps(RiderAssignment.class);
            Index uniqueActiveOrderIndex = new Index()
                    .on("orderId", Sort.Direction.ASC)
                    .named("idx_unique_active_order_assignment")
                    .unique()
                    .partial(PartialIndexFilter.of(Criteria.where("active").is(true)));
            assignmentIndexes.ensureIndex(uniqueActiveOrderIndex);
            log.info("Ensured partial unique index on rider_assignments(orderId) where active=true");

            if (!appProperties.getMongodb().isTransactionsEnabled())
            {
                log.warn("MongoDB transactions are disabled via config. Using atomic operations and compensating rollbacks.");
            }

            // Sanity ping to verify MongoDB Atlas connectivity and surface clear errors on startup.
            String dbName = mongoTemplate.getDb().getName();
            mongoTemplate.getDb().runCommand(new Document("ping", 1));
            log.info("MongoDB connection verified successfully. Active database: {}", dbName);
        }
        catch (Exception ex)
        {
            log.error("MongoDB connection FAILED! Verify MONGODB_URI and Atlas Network Access. "
                    + "Refusing to fall back to localhost. Cause: {}", ex.getClass().getSimpleName());
            throw new IllegalStateException("Failed to connect to configured MongoDB database", ex);
        }
    }
}
