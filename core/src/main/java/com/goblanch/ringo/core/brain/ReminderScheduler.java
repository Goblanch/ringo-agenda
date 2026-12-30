package com.goblanch.ringo.core.brain;

import com.goblanch.ringo.core.brain.BrainClient;
import com.goblanch.ringo.core.reminder.DueReminder;
import com.goblanch.ringo.core.reminder.ReminderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

@Component
public class ReminderScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReminderScheduler.class);

    private final ReminderService reminderService;
    private final BrainClient brainClient;

    public ReminderScheduler(ReminderService reminderService, BrainClient brainClient) {
        this.reminderService = reminderService;
        this.brainClient = brainClient;
    }

    /* Los reminders que se quedan en SENDING por un crash se vuelven a PENDING
       Se llama una vez cuando la aplicación termina de arrancar.
    */
    @EventListener(ApplicationReadyEvent.class)
    public void recoverStuckReminders(){
        int reset = reminderService.resetStuck();
        if (reset > 0){
            log.warn("{} reminder(s) were left in SENDING and will be retried", reset);
        }
    }

    // Cada minuto, en el segundo 0: pide los reminders pasados y los manda al brain
    @Scheduled(cron = "0 * * * * *")
    public void sendDueReminder() {
        for (DueReminder reminder : reminderService.claimDue()){
            try{
                brainClient.notify(reminder);
                reminderService.markSent(reminder.reminderId());
            } catch (RestClientException e){
                reminderService.release(reminder.reminderId());
                log.warn("Could not send reminder {}, will retry: {}", reminder.reminderId(), e.getMessage());
            }
        }
    }
}
