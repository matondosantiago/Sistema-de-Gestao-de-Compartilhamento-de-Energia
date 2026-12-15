package ao.ucan.energy.coordinator;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.kafka.config.TopicBuilder;

@SpringBootApplication(scanBasePackages = "ao.ucan.energy")
@EnableScheduling
public class CoordinatorApplication {
    public static void main(String[] args) {
        SpringApplication.run(CoordinatorApplication.class, args);
    }

    /** 3 partições: eventos de nós diferentes são processados em paralelo. */
    @Bean
    NewTopic coordinatorInbox() {
        return TopicBuilder.name("energy.inbox.coordinator").partitions(3).replicas(1).build();
    }
}
