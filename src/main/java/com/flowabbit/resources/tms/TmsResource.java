package com.flowabbit.resources.tms;

import com.flowabbit.FlowabbitClient;

/**
 * TMS resource namespace: {@code client.tms().origins() / rates() / shipments()
 * / trackers() / manifests() / handovers()}.
 */
public final class TmsResource {

    private final OriginsResource origins;
    private final RatesResource rates;
    private final ShipmentsResource shipments;
    private final TrackersResource trackers;
    private final ManifestsResource manifests;
    private final HandoversResource handovers;

    public TmsResource(FlowabbitClient client) {
        this.origins = new OriginsResource(client);
        this.rates = new RatesResource(client);
        this.shipments = new ShipmentsResource(client);
        this.trackers = new TrackersResource(client);
        this.manifests = new ManifestsResource(client);
        this.handovers = new HandoversResource(client);
    }

    public OriginsResource origins() {
        return origins;
    }

    public RatesResource rates() {
        return rates;
    }

    public ShipmentsResource shipments() {
        return shipments;
    }

    public TrackersResource trackers() {
        return trackers;
    }

    public ManifestsResource manifests() {
        return manifests;
    }

    public HandoversResource handovers() {
        return handovers;
    }
}
