package vn.loc.outbox;

import java.util.stream.Stream;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin.NewTopics;

@Configuration
public class Topics {

    public static final String TRANSACTIONS = "loc.transactions";
    public static final String PAYMENTS = "loc.payments";
    public static final String REFUNDS = "loc.refunds";
    public static final String SETTLEMENTS = "loc.settlements";
    public static final String CARDS = "loc.cards";
    public static final String WALLETS = "loc.wallets";
    /** Bills and phone top-ups. */
    public static final String SERVICES = "loc.services";
    public static final String GROUPS = "loc.groups";
    public static final String PAY_LATER = "loc.pay-later";
    public static final String SPENDING = "loc.spending";
    public static final int PARTITIONS = 3;

    @Bean
    static NewTopics kafkaTopics() {
        return new NewTopics(Stream.of(TRANSACTIONS, PAYMENTS, REFUNDS, SETTLEMENTS, CARDS, WALLETS, SERVICES, GROUPS, PAY_LATER, SPENDING)
                .flatMap(name -> Stream.of(name, name + "-dlt"))
                .map(name -> TopicBuilder.name(name).partitions(PARTITIONS).build())
                .toArray(NewTopic[]::new));
    }
}
