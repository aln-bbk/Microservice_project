package org.course_project.paymentservice.config;

import liquibase.Contexts;
import liquibase.LabelExpression;
import liquibase.Liquibase;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Runs MongoDB Liquibase migrations once during Payment Service startup. */
@Component
@ConditionalOnProperty(
    prefix = "app.liquibase",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = true)
public class MongoLiquibaseRunner implements ApplicationRunner {

  private final String mongoUri;
  private final String changeLog;

  public MongoLiquibaseRunner(
      @Value("${spring.mongodb.uri}") String mongoUri,
      @Value("${app.liquibase.change-log:db/changelog/db.changelog-master.yaml}") String changeLog) {
    this.mongoUri = mongoUri;
    this.changeLog = changeLog.replaceFirst("^classpath:", "");
  }

  @Override
  public void run(@NonNull ApplicationArguments args) throws Exception {
    try (Database database = DatabaseFactory.getInstance()
        .openDatabase(
            mongoUri,
            null,
            null,
            null,
            null)) {
      Liquibase liquibase = new Liquibase(
          changeLog, new ClassLoaderResourceAccessor(), database);
      liquibase.update(new Contexts(), new LabelExpression());
    }
  }
}
