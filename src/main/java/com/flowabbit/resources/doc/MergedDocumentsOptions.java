package com.flowabbit.resources.doc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Optional parameters of {@link DocumentsResource#merged}; unset / empty values
 * are left out, lists are joined with {@code ,} in the given order.
 */
public final class MergedDocumentsOptions {

    private List<String> types = Collections.emptyList();
    private List<String> sources = Collections.emptyList();
    private String printMedia;
    private List<String> documentIds = Collections.emptyList();

    /** Document type codes; all types when empty. Ignored by the server when document IDs are given. */
    public MergedDocumentsOptions types(List<String> v) {
        this.types = v == null ? Collections.emptyList() : new ArrayList<>(v);
        return this;
    }

    /**
     * {@code carrier} and / or {@code customer}; the server uses {@code carrier}
     * when empty. Ignored by the server when document IDs are given.
     */
    public MergedDocumentsOptions sources(List<String> v) {
        this.sources = v == null ? Collections.emptyList() : new ArrayList<>(v);
        return this;
    }

    /**
     * {@code thermal}, {@code a4}, {@code letter} or {@code other}; inferred by
     * the server when unset. Ignored by the server when document IDs are given.
     */
    public MergedDocumentsOptions printMedia(String v) {
        this.printMedia = v;
        return this;
    }

    /** Document IDs ({@code doc_…}, at most 50, no duplicates), merged in the given order. */
    public MergedDocumentsOptions documentIds(List<String> v) {
        this.documentIds = v == null ? Collections.emptyList() : new ArrayList<>(v);
        return this;
    }

    List<String> getTypes() {
        return types;
    }

    List<String> getSources() {
        return sources;
    }

    String getPrintMedia() {
        return printMedia;
    }

    List<String> getDocumentIds() {
        return documentIds;
    }
}
