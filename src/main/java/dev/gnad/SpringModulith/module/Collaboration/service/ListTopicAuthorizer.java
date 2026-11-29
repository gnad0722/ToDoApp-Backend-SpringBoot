package dev.gnad.SpringModulith.module.Collaboration.service;

import dev.gnad.SpringModulith.common.websocket.security.TopicSubscriptionAuthorizer;
import org.springframework.stereotype.Component;

/** /topic/lists/{listId}: the owner and active members of the list. */
@Component
public class ListTopicAuthorizer implements TopicSubscriptionAuthorizer {

    private final ListAccessService accessService;

    public ListTopicAuthorizer(ListAccessService accessService) {
        this.accessService = accessService;
    }

    @Override
    public boolean supports(String destination) {
        return destination.startsWith(ActivityService.LIST_TOPIC_PREFIX);
    }

    @Override
    public boolean canSubscribe(Integer userId, String destination) {
        String idPart = destination.substring(ActivityService.LIST_TOPIC_PREFIX.length());
        try {
            return accessService.roleOf(Integer.valueOf(idPart), userId) != null;
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
