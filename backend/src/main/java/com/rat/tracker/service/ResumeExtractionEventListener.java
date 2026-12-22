package com.rat.tracker.service;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class ResumeExtractionEventListener {

    private final ResumeExtractionWorker resumeExtractionWorker;

    public ResumeExtractionEventListener(ResumeExtractionWorker resumeExtractionWorker) {
        this.resumeExtractionWorker = resumeExtractionWorker;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onResumeUploaded(ResumeUploadedEvent event) {
        resumeExtractionWorker.process(event.sourceDocumentId());
    }
}
