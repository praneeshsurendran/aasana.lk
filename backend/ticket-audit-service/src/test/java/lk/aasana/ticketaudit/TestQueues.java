package lk.aasana.ticketaudit;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;
import software.amazon.awssdk.services.sqs.model.DeleteMessageBatchRequest;
import software.amazon.awssdk.services.sqs.model.DeleteMessageBatchResponse;
import software.amazon.awssdk.services.sqs.model.DeleteMessageBatchResultEntry;
import software.amazon.awssdk.services.sqs.model.GetQueueAttributesRequest;
import software.amazon.awssdk.services.sqs.model.GetQueueAttributesResponse;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageResponse;

import java.util.ArrayList;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@TestConfiguration(proxyBeanMethods = false)
class TestQueues {
    static final String BOOKING_QUEUE = "https://sqs.us-east-1.amazonaws.com/000000000000/booking-events-queue";
    static final String DLQ = "https://sqs.us-east-1.amazonaws.com/000000000000/booking-dlq";

    @Bean
    Broker testBroker() {
        return new Broker();
    }

    @Bean
    SqsAsyncClient sqsAsyncClient(Broker broker) {
        var sqs = mock(SqsAsyncClient.class);
        when(sqs.getQueueAttributes(any(GetQueueAttributesRequest.class)))
                .thenReturn(CompletableFuture.completedFuture(GetQueueAttributesResponse.builder().build()));
        when(sqs.receiveMessage(any(ReceiveMessageRequest.class))).thenAnswer(call -> {
            ReceiveMessageRequest request = call.getArgument(0);
            return CompletableFuture.supplyAsync(() -> broker.receive(request),
                    CompletableFuture.delayedExecutor(25, TimeUnit.MILLISECONDS));
        });
        when(sqs.deleteMessageBatch(any(DeleteMessageBatchRequest.class))).thenAnswer(call -> {
            DeleteMessageBatchRequest request = call.getArgument(0);
            request.entries().forEach(entry -> broker.acknowledged.add(entry.receiptHandle()));
            var deleted = request.entries().stream()
                    .map(entry -> DeleteMessageBatchResultEntry.builder().id(entry.id()).build()).toList();
            return CompletableFuture.completedFuture(DeleteMessageBatchResponse.builder().successful(deleted).build());
        });
        return sqs;
    }

    static class Broker {
        private final Map<String, ConcurrentLinkedQueue<Message>> queues = new ConcurrentHashMap<>();
        private final Set<String> acknowledged = ConcurrentHashMap.newKeySet();

        void offer(String queueUrl, Message message) {
            queues.computeIfAbsent(queueUrl, ignored -> new ConcurrentLinkedQueue<>()).add(message);
        }

        boolean acknowledged(Message message) {
            return acknowledged.contains(message.receiptHandle());
        }

        private ReceiveMessageResponse receive(ReceiveMessageRequest request) {
            var queue = queues.computeIfAbsent(request.queueUrl(), ignored -> new ConcurrentLinkedQueue<>());
            var messages = new ArrayList<Message>();
            for (int index = 0; index < request.maxNumberOfMessages(); index++) {
                Message next = queue.poll();
                if (next == null) {
                    break;
                }
                messages.add(next);
            }
            return ReceiveMessageResponse.builder().messages(messages).build();
        }
    }
}
