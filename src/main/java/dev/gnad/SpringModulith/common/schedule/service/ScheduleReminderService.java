package dev.gnad.SpringModulith.common.schedule.service;

import dev.gnad.SpringModulith.common.schedule.domain.Enum.ScheduleStatus;
import dev.gnad.SpringModulith.common.schedule.domain.entity.Schedule;

import dev.gnad.SpringModulith.module.Auth.domain.entity.User;
import dev.gnad.SpringModulith.module.Auth.service.AuthService;
import dev.gnad.SpringModulith.module.Collaboration.service.ListAccessService;
import dev.gnad.SpringModulith.module.ToDoList.domain.entity.ToDoList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ScheduleReminderService {
    private static final Logger log = LoggerFactory.getLogger(ScheduleReminderService.class);
    private static final ZoneId ZONE = ZoneId.of("Asia/Bangkok");

    private final ScheduleService scheduleService;
    private final ListAccessService listAccessService;
    private final AuthService authService;

    public ScheduleReminderService(ScheduleService scheduleService,
                                   ListAccessService listAccessService,
                                   AuthService authService) {
        this.scheduleService = scheduleService;
        this.listAccessService = listAccessService;
        this.authService = authService;
    }

    public void processDueSchedules() {
        LocalDate today = LocalDate.now(ZONE);

        List<Schedule> schedules = scheduleService.findDueSchedules(
                today.atStartOfDay(),
                today.plusDays(1).atStartOfDay(),
                ScheduleStatus.PENDING);

        Map<String, List<Schedule>> byUserEmail = schedules.stream()
                .collect(Collectors.groupingBy(
                        s -> s.getToDoList().getUser().getEmail()));

        byUserEmail.forEach((email, userSchedules) -> {
            try {
                scheduleService.sendDailyReminder(email, userSchedules);
            } catch (Exception e) {
                log.error("Daily reminder failed for {}", email, e);
            }
        });

        remindMembers(schedules);
    }

    /** Active members of shared lists starting today get their own reminder. */
    private void remindMembers(List<Schedule> schedules) {
        Map<Integer, List<ToDoList>> listsByMember = new LinkedHashMap<>();
        for (Schedule schedule : schedules) {
            ToDoList toDoList = schedule.getToDoList();
            try {
                for (Integer memberId : listAccessService.activeMemberIds(toDoList.getId())) {
                    listsByMember.computeIfAbsent(memberId, id -> new ArrayList<>()).add(toDoList);
                }
            } catch (Exception e) {
                log.error("Could not load members of to-do list {}", toDoList.getId(), e);
            }
        }

        listsByMember.forEach((memberId, lists) -> {
            try {
                User member = authService.getReference(memberId);
                scheduleService.sendMemberReminder(memberId, member.getEmail(), lists);
            } catch (Exception e) {
                log.error("Daily reminder failed for member {}", memberId, e);
            }
        });
    }
}
