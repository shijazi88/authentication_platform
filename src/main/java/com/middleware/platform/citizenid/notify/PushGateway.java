package com.middleware.platform.citizenid.notify;

import com.middleware.platform.citizenid.domain.PushProvider;

/** One push service (FCM, APNs). Called outside any database transaction. */
public interface PushGateway {

    PushProvider provider();

    /** False until the credentials are set; pushes for this provider are then SKIPPED. */
    boolean configured();

    PushResult send(PushRequest request);
}
