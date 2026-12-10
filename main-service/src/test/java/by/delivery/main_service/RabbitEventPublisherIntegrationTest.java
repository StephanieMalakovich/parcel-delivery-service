package by.delivery.main_service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.AnonymousQueue;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.DockerImageName;

import by.delivery.main_service.dto.CreateOrderRequest;
import by.delivery.main_service.dto.OrderResponse;
import by.delivery.main_service.dto.ParcelRequest;
import by.delivery.main_service.repository.ClientRepository;
import by.delivery.main_service.repository.CourierRepository;
import by.delivery.main_service.repository.CourierZoneRepository;
import by.delivery.main_service.repository.ZoneRepository;
import by.delivery.main_service.repository.entity.Client;
import by.delivery.main_service.repository.entity.Courier;
import by.delivery.main_service.repository.entity.CourierZone;
import by.delivery.main_service.repository.entity.ParcelSize;
import by.delivery.main_service.repository.entity.Zone;
import by.delivery.main_service.service.OrderService;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@Import({TestcontainersConfiguration.class, RabbitEventPublisherIntegrationTest.RabbitConfig.class})
class RabbitEventPublisherIntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger(9000);

    @TestConfiguration(proxyBeanMethods = false)
    static class RabbitConfig {
        @Bean
        @ServiceConnection
        RabbitMQContainer rabbitContainer() {
            return new RabbitMQContainer(DockerImageName.parse("rabbitmq:4-management"));
        }
    }

    @Autowired
    private AmqpAdmin amqpAdmin;

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate tx;

    @Autowired
    private OrderService orderService;

    @Autowired
    private ZoneRepository zoneRepository;

    @Autowired
    private ClientRepository clientRepository;

    @Autowired
    private CourierRepository courierRepository;

    @Autowired
    private CourierZoneRepository courierZoneRepository;

    private String queue;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("""
                TRUNCATE TABLE reviews, parcels, courier_zones, notifications, orders, clients, couriers, zones
                RESTART IDENTITY CASCADE
                """);
        TopicExchange exchange = new TopicExchange("parcel.events", true, false);
        amqpAdmin.declareExchange(exchange);
        Queue listener = new AnonymousQueue();
        queue = amqpAdmin.declareQueue(listener);
        amqpAdmin.declareBinding(BindingBuilder.bind(listener).to(exchange).with("#"));
    }

    @Test
    void newOrderIsPublishedWithZoneCouriersAsRecipients() {
        Zone zone = newZone();
        Client client = newClient();
        Courier first = newCourier(zone);
        Courier second = newCourier(zone);

        OrderResponse order = newOrder(client, zone);

        Message message = rabbitTemplate.receive(queue, 5000);
        assertThat(message).isNotNull();
        MessageProperties props = message.getMessageProperties();
        assertThat(props.getReceivedRoutingKey()).isEqualTo("order.created");
        assertThat(props.getContentType()).isEqualTo(MessageProperties.CONTENT_TYPE_JSON);
        assertThat(props.getType()).isEqualTo("NEW_ORDER");

        Map<?, ?> body = jsonMapper.readValue(message.getBody(), Map.class);
        assertThat(body.get("eventId")).isEqualTo(props.getMessageId());
        assertThat(body.get("orderId")).isEqualTo(order.id());
        assertThat(body.get("clientUserId")).isEqualTo(client.getUserId());
        assertThat((List<?>) body.get("courierUserIds"))
                .containsExactlyInAnyOrder(first.getUserId(), second.getUserId());
    }

    @Test
    void cancellationIsPublishedOnceAsOrderCancelled() {
        Zone zone = newZone();
        Client client = newClient();
        OrderResponse order = newOrder(client, zone);
        assertThat(rabbitTemplate.receive(queue, 5000)).isNotNull(); // order.created

        orderService.cancelOrderByClient(client.getUserId(), order.id());

        Message message = rabbitTemplate.receive(queue, 5000);
        assertThat(message).isNotNull();
        assertThat(message.getMessageProperties().getReceivedRoutingKey()).isEqualTo("order.cancelled");
        Map<?, ?> body = jsonMapper.readValue(message.getBody(), Map.class);
        assertThat(body.get("cancelledBy")).isEqualTo("CLIENT");
        assertThat(body.get("clientUserId")).isEqualTo(client.getUserId());

        assertThat(rabbitTemplate.receive(queue, 1000)).isNull();
    }

    private Zone newZone() {
        Zone zone = new Zone();
        zone.setName("Rabbit-зона-" + SEQ.incrementAndGet());
        return zoneRepository.save(zone);
    }

    private Client newClient() {
        Client client = new Client();
        client.setUserId(String.valueOf(SEQ.incrementAndGet()));
        client.setFullName("Клиент");
        return clientRepository.save(client);
    }

    private Courier newCourier(Zone zone) {
        return tx.execute(status -> {
            Courier courier = new Courier();
            courier.setUserId(String.valueOf(SEQ.incrementAndGet()));
            courier.setFullName("Курьер " + courier.getUserId());
            courierRepository.save(courier);
            courierZoneRepository.save(new CourierZone(courier, zone));
            return courier;
        });
    }

    private OrderResponse newOrder(Client client, Zone zone) {
        return orderService.createOrder(client.getUserId(), new CreateOrderRequest(
                zone.getId(),
                "ул. Молодогвардейская 151",
                "Московское шоссе 34",
                new ParcelRequest(new BigDecimal("2.50"), ParcelSize.SMALL, "Документы")));
    }
}
