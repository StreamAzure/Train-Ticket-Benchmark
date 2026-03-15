package delivery.mq;

import delivery.config.Queues;
import delivery.entity.Delivery;
import delivery.repository.DeliveryRepository;
import edu.fudan.common.util.JsonUtils;

import org.apache.skywalking.apm.agent.core.context.CarrierItem;
import org.apache.skywalking.apm.agent.core.context.ContextCarrier;
import org.apache.skywalking.apm.agent.core.context.ContextManager;
import org.apache.skywalking.apm.agent.core.context.trace.SpanLayer;
import org.apache.skywalking.apm.agent.core.context.trace.AbstractSpan;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class RabbitReceive {

    private static final Logger logger = LoggerFactory.getLogger(RabbitReceive.class);

    @Autowired
    private DeliveryRepository deliveryRepository;

    @RabbitListener(queues = Queues.queueName, concurrency = "2")
    public void process(Message message) {
        // Extract SkyWalking propagation context from AMQP message headers
        // and rebuild the Entry span on this worker thread so DB calls are linked
        ContextCarrier carrier = new ContextCarrier();
        CarrierItem item = carrier.items();
        while (item.hasNext()) {
            item = item.next();
            String headerValue = (String) message.getMessageProperties()
                    .getHeader(item.getHeadKey());
            if (headerValue != null) {
                item.setHeadValue(headerValue);
            }
        }
        AbstractSpan span = ContextManager.createEntrySpan(
                "RabbitMQ/food_delivery/Consumer", carrier);
        SpanLayer.asMQ(span);

        try {
            String payload = new String(message.getBody());
            Delivery delivery = JsonUtils.json2Object(payload, Delivery.class);

            if (delivery == null) {
                logger.error("[process][json2Object][Receive delivery object is null error]");
                return;
            }
            logger.info("[process][Receive delivery object][delivery object: {}]" + delivery);

            if (delivery.getId() == null) {
                delivery.setId(UUID.randomUUID().toString());
            } else {
                if (deliveryRepository.findByOrderId(delivery.getOrderId()) != null) {
                    logger.info("[process][Delivery object already processed][orderId: {}]",
                            delivery.getOrderId());
                    return;
                }
            }

            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                e.printStackTrace();
            }

            try {
                deliveryRepository.save(delivery);
                logger.info("[process][Save delivery object into database success]");
            } catch (Exception e) {
                logger.error("[process][deliveryRepository.save][failed][exception: {}]",
                        e.toString());
            }
        } finally {
            ContextManager.stopSpan();
        }
    }
}
