package com.dellivery.ndr.tms;

import java.util.ArrayList;
import java.util.List;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Typed access to the TMS endpoints. One instance per API key. */
public final class TmsClient {
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final TmsHttp http;
    private final String tenantRef;

    TmsClient(TmsHttp http, String tenantRef) {
        this.http = http;
        this.tenantRef = tenantRef;
    }

    public String tenantRef() { return tenantRef; }

    public List<JsonNode> openNdrs() {
        List<JsonNode> all = new ArrayList<>();
        int page = 1;
        while (true) {
            JsonNode body = JSON.readTree(http.get("/v1/ndr?status=open&per_page=50&page=" + page, true));
            items(body).forEach(all::add);
            JsonNode next = body.path("next_page");
            if (next.isNull() || next.isMissingNode()) return all;
            page = next.asInt();
        }
    }

    public JsonNode ndr(String awb) {
        return JSON.readTree(http.get("/v1/ndr?awb=" + safe(awb), false));
    }

    public JsonNode shipment(String awb) {
        return JSON.readTree(http.get("/v1/shipments/" + safe(awb), false));
    }

    public JsonNode pincode(String pincode) {
        if (!pincode.matches("[1-9]\\d{5}")) throw new IllegalArgumentException("Pincode must be 6 digits");
        return JSON.readTree(http.get("/v1/pincodes/" + pincode, false));
    }

    void write(String awb, String action, String json, String idempotencyKey) {
        http.post("/v1/shipments/" + safe(awb) + "/" + action, json, idempotencyKey);
    }

    /** The list field's name is not documented, so take the first array in the response. */
    private static JsonNode items(JsonNode body) {
        if (body.isArray()) return body;
        for (var field : body.properties()) {
            if (field.getValue().isArray()) return field.getValue();
        }
        throw new TmsException(200, false, "No list found in the NDR response");
    }

    /** AWBs come from requests, so they must not be able to change the URL path. */
    private static String safe(String awb) {
        if (!awb.matches("[A-Za-z0-9_-]{1,40}")) throw new IllegalArgumentException("Invalid AWB");
        return awb;
    }
}
