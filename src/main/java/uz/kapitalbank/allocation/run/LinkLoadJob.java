package uz.kapitalbank.allocation.run;

import org.quartz.Job;
import org.quartz.JobExecutionContext;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.UUID;

public class LinkLoadJob implements Job {

    static final String LINK_LOAD_ID = "linkLoadId";

    @Autowired
    private CalcRunQueue queue;

    @Override
    public void execute(JobExecutionContext context) {
        queue.enqueueScheduledLinkLoad(UUID.fromString(context.getMergedJobDataMap().getString(LINK_LOAD_ID)));
    }
}
