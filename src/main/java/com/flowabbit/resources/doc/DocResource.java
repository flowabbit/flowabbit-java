package com.flowabbit.resources.doc;

import com.flowabbit.FlowabbitClient;

/** Document center namespace: {@code client.doc().documents()}. */
public final class DocResource {

    private final DocumentsResource documents;

    public DocResource(FlowabbitClient client) {
        this.documents = new DocumentsResource(client);
    }

    public DocumentsResource documents() {
        return documents;
    }
}
