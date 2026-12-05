package com.flowabbit.resources.doc;

import com.flowabbit.ApiResponse;
import com.flowabbit.BinaryResponse;
import com.flowabbit.FlowabbitClient;
import com.flowabbit.resources.tms.Paths;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Documents of a parent record: {@code refType} is {@code waybill}
 * ({@code ref} = shipment ID {@code shp_…}), {@code manifest} (manifest batch
 * number) or {@code handover} (handover number). Parameters are sent as given;
 * the SDK does not filter or reorder documents. Every operation is a GET and is
 * retried automatically on network error / 429 / 5xx.
 */
public final class DocumentsResource {

    private final FlowabbitClient client;

    public DocumentsResource(FlowabbitClient client) {
        this.client = client;
    }

    /**
     * {@code GET /doc/documents}: the active documents of one parent record that
     * you can see, each with its {@code download_path}.
     */
    public ApiResponse list(String refType, String ref) {
        Map<String, Object> query = new LinkedHashMap<>();
        query.put("ref_type", refType);
        query.put("ref", ref);
        return client.internalRequest("GET", Paths.withQuery("/doc/documents", query), null, false);
    }

    /** {@code GET /doc/documents/{id}}: one document (any status). */
    public ApiResponse get(String documentId) {
        return client.internalRequest("GET", "/doc/documents/" + Paths.segment("documentId", documentId), null, false);
    }

    /**
     * {@code GET /doc/documents/{id}/file}: the document file. A stored file
     * answers 302 with a short-lived signed link; the SDK follows it without
     * the {@code Authorization} header. A handover sheet is rendered on demand
     * and returned as PDF directly.
     */
    public BinaryResponse download(String documentId) {
        return client.internalDownload("/doc/documents/" + Paths.segment("documentId", documentId) + "/file");
    }

    /** {@code GET /doc/documents/merged} with the server defaults (active carrier-side documents). */
    public BinaryResponse merged(String refType, String ref) {
        return merged(refType, ref, null);
    }

    /**
     * {@code GET /doc/documents/merged}: one PDF merging documents of the parent
     * record page by page. By default only active carrier-side documents are
     * merged; set {@code sources} (carrier, customer) or {@code documentIds} to
     * include the documents you uploaded. {@code options} may be {@code null}.
     */
    public BinaryResponse merged(String refType, String ref, MergedDocumentsOptions options) {
        Map<String, Object> query = new LinkedHashMap<>();
        query.put("ref_type", refType);
        query.put("ref", ref);
        if (options != null) {
            query.put("types", csv(options.getTypes()));
            query.put("sources", csv(options.getSources()));
            query.put("print_media", options.getPrintMedia() == null || options.getPrintMedia().isEmpty()
                    ? null : options.getPrintMedia());
            query.put("document_ids", csv(options.getDocumentIds()));
        }
        return client.internalDownload(Paths.withQuery("/doc/documents/merged", query));
    }

    /**
     * {@code GET /doc/document-types}: the document types you may receive (open
     * enum: ignore types you do not know).
     */
    public ApiResponse types() {
        return client.internalRequest("GET", "/doc/document-types", null, false);
    }

    private static String csv(List<String> values) {
        return values.isEmpty() ? null : String.join(",", values);
    }
}
