package ao.ucan.energy.node;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(scanBasePackages = "ao.ucan.energy")
@EnableScheduling
public class NodeApplication {
    public static void main(String[] args) {
        SpringApplication.run(NodeApplication.class, args);
    }

    @Bean
    NewTopic nodeInbox(@Value("${node.id}") String id) {
        return TopicBuilder.name("energy.inbox." + id).partitions(1).replicas(1).build();
    }
}
