/* Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.flowable.rest.openapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

/**
 * Checks the update of the published Swagger 2.0 specification of the process REST API with the four operations of
 * {@code org.flowable.rest.service.api.management.EnginePropertiesResource}, and that the rest of the file is unchanged.
 * <p>
 * The file stays Swagger 2.0. The new operations follow the conventions of the file, which the swagger-maven-plugin of
 * flowable-app-rest produced from the Swagger 2 annotations: the operation id is the handler method name, the summary is
 * the {@code @ApiOperation} value, the responses are the {@code @ApiResponses}, a void handler has responses without a
 * schema, and each operation has {@code security: [basicAuth: []]} from {@code @Api(authorizations = @Authorization("basicAuth"))}.
 */
class EnginePropertiesSwaggerUpdateSpecTest {

    private static final String SPEC = "docs/public-api/references/swagger/process/flowable-swagger-process.yaml";

    private static final String COLLECTION = "/management/engine-properties";
    private static final String SINGLE = "/management/engine-properties/{}";

    /** {@code @ApiOperation(tags = { "EngineProperties" })} on each handler; it replaces the {@code @Api(tags = { "Properties" })} of the class. */
    private static final String TAG = "EngineProperties";
    private static final Set<String> TAGS_OF_THE_CODE = Set.of("EngineProperties", "Properties");

    /**
     * SHA-256 of the canonical form (see {@link #canonical(JsonNode)}) of each top-level entry of the file before the
     * update. The check compares the parsed tree, not the text, so a file saved again by a YAML library, with other quotes,
     * line breaks or key order, has the same digests. One digest per entry tells which part of the file changed.
     */
    private static final Map<String, String> DIGESTS_BEFORE_UPDATE = Map.of(
            "swagger", "7652d4ae042d7ed0075a5c08f1e9314309fc97f6baf49ab80e729d5d4ddef63f",
            "info", "25c5a399c021aeb33c96468323a1dbf78360f9a0f09464db358c1569f73aca21",
            "basePath", "6c5e754042761c4abd5b93948599188740f51d47e4ca3a190dbb9a40fbdcef13",
            "tags", "05db427997d2a856244cbfcb2dbc70fc2d901925c6cdd2c50a25298454da3527",
            "schemes", "a9f23d005caedb51b0f821d9a037dbcfa08cf4e06a7e1e10bf264a2dadda33cb",
            "paths", "36764a43c0900fcdfc129ebc0a63e8645d512da5a159f7050564f04952820787",
            "securityDefinitions", "6759928d1dba085b8a325756c86f300a283a7e1605c0c0de89352cc2f20f680f",
            "definitions", "92e153a3350ad53c58b1f33f4572b93a219d8612c7ade34fdde0857ac32c3437");

    /** The definitions of the file before the update. Any other definition is new, and is checked by the operation tests. */
    private static final Set<String> DEFINITIONS_BEFORE_UPDATE = Set.of(
            "Artifact", "AttachmentResponse", "BaseElement", "BatchPartResponse", "BatchResponse", "BpmnModel", "CommentRequest",
            "CommentResponse", "DataResponse", "DataResponseBatchResponse", "DataResponseDeploymentResponse",
            "DataResponseEventSubscriptionResponse", "DataResponseExecutionResponse", "DataResponseGroupResponse",
            "DataResponseHistoricActivityInstanceResponse", "DataResponseHistoricDetailResponse",
            "DataResponseHistoricProcessInstanceResponse", "DataResponseHistoricTaskInstanceResponse",
            "DataResponseHistoricTaskLogEntryResponse", "DataResponseHistoricVariableInstanceResponse", "DataResponseJobResponse",
            "DataResponseListMapStringObject", "DataResponseModelResponse", "DataResponseProcessDefinitionResponse",
            "DataResponseProcessInstanceResponse", "DataResponseTaskResponse", "DataResponseUserResponse", "DataSpec", "DataStore",
            "DecisionTableResponse", "DeploymentResourceResponse", "DeploymentResponse", "Escalation", "EventListener", "EventResponse",
            "EventSubscriptionResponse", "ExecutionActionRequest", "ExecutionChangeActivityStateRequest", "ExecutionQueryRequest",
            "ExecutionResponse", "ExecutionVariableCollectionResource", "ExecutionVariableResource", "ExtensionAttribute",
            "ExtensionElement", "FieldExtension", "FlowElement", "FlowableListener", "FormDataResponse", "FormDefinitionResponse",
            "GraphicInfo", "GroupRequest", "GroupResponse", "HistoricActivityInstanceQueryRequest", "HistoricActivityInstanceResponse",
            "HistoricDetailQueryRequest", "HistoricDetailResponse", "HistoricIdentityLinkResponse", "HistoricProcessInstanceQueryRequest",
            "HistoricProcessInstanceResponse", "HistoricTaskInstanceQueryRequest", "HistoricTaskInstanceResponse",
            "HistoricTaskLogEntryResponse", "HistoricVariableInstanceQueryRequest", "HistoricVariableInstanceResponse", "IOSpecification",
            "Import", "InjectActivityRequest", "Interface", "ItemDefinition", "JobResponse", "Lane", "MembershipRequest",
            "MembershipResponse", "Message", "MessageFlow", "ModelRequest", "ModelResponse", "Operation", "Pool", "Process",
            "ProcessDefinitionActionRequest", "ProcessDefinitionResponse", "ProcessEngineInfoResponse", "ProcessInstanceActionRequest",
            "ProcessInstanceCreateRequest", "ProcessInstanceQueryRequest", "ProcessInstanceResponse",
            "ProcessInstanceVariableCollectionResource", "ProcessInstanceVariableResource", "QueryVariable", "Resource",
            "RestActionRequest", "RestEnumFormProperty", "RestFormProperty", "RestIdentityLink", "RestVariable", "Signal",
            "SignalEventReceivedRequest", "SubmitFormRequest", "TableMetaData", "TableResponse", "TaskActionRequest",
            "TaskAttachmentCollectionResource", "TaskQueryRequest", "TaskRequest", "TaskResponse", "TaskVariableCollectionResource",
            "TaskVariableResource", "UserInfoRequest", "UserInfoResponse", "UserRequest", "UserResponse", "ValuedDataObject");

    /** The names of the top-level tags of the file before the update. */
    private static final Set<String> TAGS_BEFORE_UPDATE = Set.of(
            "Batch parts", "Batches", "Database tables", "Deployment", "Engine", "Event subscriptions", "Executions", "Forms", "Groups",
            "Historic Task Log Entries", "History", "History Process", "History Task", "Jobs", "Models", "Process Definitions",
            "Process Instance Identity Links", "Process Instance Variables", "Process Instances", "Query", "Runtime",
            "Task Attachments", "Task Comments", "Task Identity Links", "Task Variables", "Tasks", "Users");

    private static JsonNode spec;

    @BeforeAll
    static void loadSpec() {
        spec = new YAMLMapper().readTree(find(SPEC).toFile());
    }

    @Test
    void staysSwagger20() {
        // The Swagger 2.0 specification requires the string "2.0"; an unquoted 2.0 in YAML is a number.
        assertThat(spec.path("swagger").isString()).as("swagger is the string \"2.0\", not the number 2.0").isTrue();
        assertThat(spec.path("swagger").asString()).as("the file stays a Swagger 2.0 document").isEqualTo("2.0");
        assertThat(spec.has("openapi")).as("the file is not converted to OpenAPI 3").isFalse();
        assertThat(spec.has("components")).as("Swagger 2.0 keeps schemas under definitions, not components").isFalse();
    }

    @Test
    void addsTheFourEnginePropertiesOperations() {
        Set<String> engineProperties = new TreeSet<>();
        for (String op : operations(spec)) {
            String path = op.substring(op.indexOf(' ') + 1);
            if (path.equals(COLLECTION) || path.startsWith(COLLECTION + "/")) {
                engineProperties.add(op);
            }
        }
        assertThat(engineProperties).as("the operations of EnginePropertiesResource").containsExactlyInAnyOrder(
                "GET " + COLLECTION,
                "POST " + COLLECTION,
                "PUT " + SINGLE,
                "DELETE " + SINGLE);
    }

    @Test
    void keepsTheRestOfTheFileUnchanged() {
        ObjectNode rest = (ObjectNode) spec.deepCopy();

        ObjectNode paths = (ObjectNode) rest.path("paths");
        for (String path : new ArrayList<>(paths.propertyNames())) {
            String normalized = normalizePath(path);
            if (normalized.equals(COLLECTION) || normalized.equals(SINGLE)) {
                paths.remove(path);
            }
        }

        ObjectNode definitions = (ObjectNode) rest.path("definitions");
        for (String name : new ArrayList<>(definitions.propertyNames())) {
            if (!DEFINITIONS_BEFORE_UPDATE.contains(name)) {
                definitions.remove(name);
            }
        }

        // The new tags may be listed at the top level, as the file lists every tag of its operations; only tags of the code.
        ArrayNode tags = (ArrayNode) rest.path("tags");
        for (int i = tags.size() - 1; i >= 0; i--) {
            String name = tags.get(i).path("name").asString();
            if (!TAGS_BEFORE_UPDATE.contains(name)) {
                assertThat(TAGS_OF_THE_CODE).as("new top-level tag '" + name + "' is a tag of EnginePropertiesResource").contains(name);
                tags.remove(i);
            }
        }

        Map<String, String> digests = new TreeMap<>();
        rest.properties().forEach(e -> digests.put(e.getKey(), sha256(canonical(e.getValue()))));
        assertThat(digests.keySet()).as("top-level entries of the file").containsExactlyInAnyOrderElementsOf(DIGESTS_BEFORE_UPDATE.keySet());
        DIGESTS_BEFORE_UPDATE.forEach((key, digest) -> assertThat(digests.get(key))
                .as("'" + key + "' is as before the update, apart from the engine-properties paths, the new definitions and the new "
                        + "top-level tags: no other entry may change")
                .isEqualTo(digest));
    }

    @Test
    void allReferencesResolve() {
        assertReferencesResolve(spec);
    }

    @Test
    void operationsFollowTheConventionsOfTheFile() {
        Map<String, String> operationIds = new LinkedHashMap<>();
        // The swagger-maven-plugin writes the handler method name as the operation id: no nickname is set in the code.
        operationIds.put("GET " + COLLECTION, "getEngineProperties");
        operationIds.put("POST " + COLLECTION, "createEngineProperty");
        operationIds.put("PUT " + SINGLE, "updateEngineProperty");
        operationIds.put("DELETE " + SINGLE, "deleteEngineProperty");

        operationIds.forEach((key, operationId) -> {
            JsonNode op = operation(spec, key);
            assertThat(op.path("operationId").asString()).as(key + " operationId").isEqualTo(operationId);
            assertThat(strings(op.path("tags"))).as(key + " tags (@ApiOperation tags)").containsExactly(TAG);
            assertThat(op.path("security").size()).as(key + " security").isEqualTo(1);
            assertThat(op.path("security").path(0).propertyNames()).as(key + " security (@Authorization basicAuth)").containsExactly("basicAuth");
            assertThat(op.path("security").path(0).path("basicAuth").isArray() && op.path("security").path(0).path("basicAuth").isEmpty())
                    .as(key + " basicAuth has no scopes").isTrue();
            // Each mapping has produces = "application/json" and no consumes. Spring reads the @RequestBody as JSON, so a
            // consumes of application/json says the same as no consumes; both are accepted.
            assertThat(strings(op.path("produces"))).as(key + " produces").containsExactly("application/json");
            assertThat(strings(op.path("consumes"))).as(key + " consumes").isSubsetOf("application/json");
            // @ApiOperation has no notes: the description is empty, as the file writes it, or left out.
            assertThat(text(op.path("description"))).as(key + " description (no notes in @ApiOperation)").isEmpty();
            assertThat(op.path("deprecated").asBoolean(false)).as(key + " deprecated").isFalse();
        });
    }

    @Test
    void summariesAreTheApiOperationValues() {
        assertThat(text(operation(spec, "GET " + COLLECTION).path("summary"))).as("getEngineProperties summary (@ApiOperation value)").isEqualTo("Get all engine properties");
        assertThat(text(operation(spec, "POST " + COLLECTION).path("summary"))).as("createEngineProperty summary (@ApiOperation value)").isEqualTo("Create a new engine property");
        assertThat(text(operation(spec, "PUT " + SINGLE).path("summary"))).as("updateEngineProperty summary (@ApiOperation value)").isEqualTo("Update an engine property");
        assertThat(text(operation(spec, "DELETE " + SINGLE).path("summary"))).as("deleteEngineProperty summary (@ApiOperation value)").isEqualTo("Delete an engine property");
    }

    @Test
    void getEnginePropertiesReturnsAMapOfStrings() {
        JsonNode op = operation(spec, "GET " + COLLECTION);
        assertThat(parameters(op)).as("getEngineProperties has no parameters").isEmpty();
        assertThat(responses(op)).as("getEngineProperties responses").containsExactly("200");

        JsonNode ok = response(op, "200");
        assertThat(text(ok.path("description"))).as("getEngineProperties 200 description (@ApiResponse message)").isEqualTo("Indicates that engine properties were found and returned.");
        // The handler returns Map<String, String>.
        JsonNode schema = resolve(spec, ok.path("schema"));
        assertThat(schema.path("type").asString()).as("200 schema of getEngineProperties is a map").isEqualTo("object");
        assertThat(schema.path("properties").isEmpty()).as("a map has no fixed properties").isTrue();
        JsonNode values = schema.path("additionalProperties");
        assertThat(values.isObject()).as("additionalProperties of the map is a schema").isTrue();
        assertThat(resolve(spec, values).path("type").asString()).as("the values of the map are strings").isEqualTo("string");
    }

    @Test
    void createEnginePropertyTakesThePropertyAndAnswers201() {
        JsonNode op = operation(spec, "POST " + COLLECTION);
        List<JsonNode> params = parameters(op);
        assertThat(params).as("createEngineProperty has only the @RequestBody").hasSize(1);
        assertPropertyRequestBody(op);

        // @ResponseStatus(HttpStatus.CREATED) on a void handler: no 200.
        assertThat(responses(op)).as("createEngineProperty responses").containsExactlyInAnyOrder("201", "409");
        assertResponse(op, "201", "Indicates the property is created");
        assertResponse(op, "409", "Indicates the property already exists");
    }

    @Test
    void updateEnginePropertyTakesTheNameInThePathAndTheProperty() {
        JsonNode op = operation(spec, "PUT " + SINGLE);
        assertThat(parameters(op)).as("updateEngineProperty has the path variable and the @RequestBody").hasSize(2);
        assertEnginePropertyPathParameter(op, "PUT " + SINGLE);
        assertPropertyRequestBody(op);

        // No @ResponseStatus: a void handler answers 200.
        assertThat(responses(op)).as("updateEngineProperty responses").containsExactlyInAnyOrder("200", "404");
        assertResponse(op, "200", "Indicates the property is updated");
        assertResponse(op, "404", "Indicates the property is not found");
    }

    @Test
    void deleteEnginePropertyTakesTheNameInThePathAndAnswers204() {
        JsonNode op = operation(spec, "DELETE " + SINGLE);
        assertThat(parameters(op)).as("deleteEngineProperty has only the path variable").hasSize(1);
        assertEnginePropertyPathParameter(op, "DELETE " + SINGLE);

        // code = 204 and @ResponseStatus(HttpStatus.NO_CONTENT) on a void handler.
        assertThat(responses(op)).as("deleteEngineProperty responses").containsExactlyInAnyOrder("204", "404");
        assertResponse(op, "204", "Indicates the property was found and has been deleted. Response-body is intentionally empty.");
        assertResponse(op, "404", "Indicates the requested property was not found.");
    }

    /** {@code @ApiParam(name = "engineProperty") @PathVariable String engineProperty}. */
    private static void assertEnginePropertyPathParameter(JsonNode op, String key) {
        String path = pathOf(spec, key);
        String variable = path.substring(path.lastIndexOf('{') + 1, path.lastIndexOf('}'));
        List<JsonNode> inPath = parameters(op).stream().filter(p -> "path".equals(p.path("in").asString())).toList();
        assertThat(inPath).as(key + " has one path parameter").hasSize(1);
        JsonNode p = inPath.get(0);
        assertThat(p.path("name").asString()).as(key + " path parameter is the variable of " + path).isEqualTo(variable);
        assertThat(p.path("required").asBoolean(false)).as(key + " path parameter is required").isTrue();
        assertThat(p.path("type").asString()).as(key + " path parameter is a String").isEqualTo("string");
    }

    /** {@code @RequestBody PropertyRequestBody propertyRequestBody}: a JSON body with the name and value of the property. */
    private static void assertPropertyRequestBody(JsonNode op) {
        String id = op.path("operationId").asString();
        List<JsonNode> bodies = parameters(op).stream().filter(p -> "body".equals(p.path("in").asString())).toList();
        assertThat(bodies).as(id + " has one body parameter (@RequestBody)").hasSize(1);
        JsonNode body = bodies.get(0);
        // @RequestBody is required by default, and the file writes required: false for each @RequestBody: both are accepted.
        assertThat(body.path("schema").isObject()).as(id + " body has a schema").isTrue();

        JsonNode schema = resolve(spec, body.path("schema"));
        assertThat(schema.path("type").asString()).as(id + " body schema is an object").isEqualTo("object");
        Map<String, JsonNode> properties = properties(spec, schema);
        // PropertyRequestBody has getName/setName and getValue/setValue, both String, and nothing else.
        assertThat(properties.keySet()).as(id + " body properties (PropertyRequestBody)").containsExactlyInAnyOrder("name", "value");
        properties.forEach((name, property) -> assertThat(property.path("type").asString()).as(id + " body property " + name).isEqualTo("string"));
        // No annotation on PropertyRequestBody marks a field as required.
        assertThat(strings(schema.path("required"))).as(id + " body schema has no required properties").isEmpty();
    }

    /** A void handler: the response has the @ApiResponse message and no body. */
    private static void assertResponse(JsonNode op, String status, String description) {
        String id = op.path("operationId").asString();
        JsonNode response = response(op, status);
        assertThat(text(response.path("description"))).as(id + " " + status + " description (@ApiResponse message)").isEqualTo(description);
        assertThat(response.has("schema")).as(id + " " + status + " has no body: the handler is void").isFalse();
    }

    // ---- Swagger 2.0 document helpers ----

    private static final Set<String> HTTP_METHODS = Set.of("get", "put", "post", "delete", "patch", "head", "options");

    private static Path find(String file) {
        for (Path dir = Path.of("").toAbsolutePath(); dir != null; dir = dir.getParent()) {
            Path candidate = dir.resolve(file);
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
        }
        return fail("The file " + file + " was not found in the project root");
    }

    /** "METHOD /path" of every operation, with each path variable written as {}. */
    private static Set<String> operations(JsonNode doc) {
        Set<String> result = new TreeSet<>();
        for (Map.Entry<String, JsonNode> path : doc.path("paths").properties()) {
            for (Map.Entry<String, JsonNode> op : resolve(doc, path.getValue()).properties()) {
                if (HTTP_METHODS.contains(op.getKey())) {
                    result.add(op.getKey().toUpperCase() + " " + normalizePath(path.getKey()));
                }
            }
        }
        return result;
    }

    private static String normalizePath(String path) {
        return path.replaceAll("\\{[^}]*}", "{}");
    }

    private static String pathOf(JsonNode doc, String key) {
        String path = key.substring(key.indexOf(' ') + 1);
        for (String candidate : doc.path("paths").propertyNames()) {
            if (normalizePath(candidate).equals(path)) {
                return candidate;
            }
        }
        return fail("No path " + path + " in the specification");
    }

    /** The operation "METHOD /path", with the parameters of its path item merged in, as a Swagger reader sees it. */
    private static JsonNode operation(JsonNode doc, String key) {
        String method = key.substring(0, key.indexOf(' ')).toLowerCase();
        JsonNode item = resolve(doc, doc.path("paths").path(pathOf(doc, key)));
        JsonNode op = item.path(method);
        assertThat(op.isObject()).as(key + " is in the specification").isTrue();
        if (!item.path("parameters").isArray()) {
            return op;
        }
        ObjectNode merged = (ObjectNode) op.deepCopy();
        ArrayNode params = merged.has("parameters") ? (ArrayNode) merged.get("parameters") : merged.putArray("parameters");
        for (JsonNode p : item.path("parameters")) {
            JsonNode resolved = resolve(doc, p);
            boolean overridden = false;
            for (JsonNode own : op.path("parameters")) {
                JsonNode r = resolve(doc, own);
                overridden |= r.path("name").equals(resolved.path("name")) && r.path("in").equals(resolved.path("in"));
            }
            if (!overridden) {
                params.add(p);
            }
        }
        return merged;
    }

    /** The parameters of an operation, with $ref resolved. */
    private static List<JsonNode> parameters(JsonNode op) {
        List<JsonNode> result = new ArrayList<>();
        op.path("parameters").forEach(p -> result.add(resolve(spec, p)));
        return result;
    }

    private static Set<String> responses(JsonNode op) {
        return new TreeSet<>(op.path("responses").propertyNames());
    }

    private static JsonNode response(JsonNode op, String status) {
        JsonNode response = resolve(spec, op.path("responses").path(status));
        assertThat(response.isObject()).as(status + " response of " + op.path("operationId").asString()).isTrue();
        return response;
    }

    private static JsonNode resolve(JsonNode doc, JsonNode node) {
        int depth = 0;
        while (node != null && node.has("$ref")) {
            String ref = node.get("$ref").asString();
            assertThat(ref).as("local reference").startsWith("#/");
            node = doc.at(ref.substring(1));
            assertThat(node.isMissingNode()).as("target of " + ref).isFalse();
            assertThat(++depth).as("reference chain of " + ref).isLessThan(20);
        }
        return node;
    }

    /** The properties of a schema, merged over allOf, with each property schema resolved. */
    private static Map<String, JsonNode> properties(JsonNode doc, JsonNode schema) {
        Map<String, JsonNode> result = new LinkedHashMap<>();
        JsonNode resolved = resolve(doc, schema);
        resolved.path("allOf").forEach(part -> result.putAll(properties(doc, part)));
        resolved.path("properties").properties().forEach(e -> result.put(e.getKey(), resolve(doc, e.getValue())));
        return result;
    }

    private static void assertReferencesResolve(JsonNode node) {
        if (node.isObject()) {
            if (node.has("$ref") && node.get("$ref").isString()) {
                resolve(spec, node);
            }
            node.forEach(EnginePropertiesSwaggerUpdateSpecTest::assertReferencesResolve);
        } else if (node.isArray()) {
            node.forEach(EnginePropertiesSwaggerUpdateSpecTest::assertReferencesResolve);
        }
    }

    private static List<String> strings(JsonNode array) {
        List<String> result = new ArrayList<>();
        array.forEach(e -> result.add(e.asString()));
        return result;
    }

    private static String text(JsonNode node) {
        return node.isMissingNode() || node.isNull() ? "" : normalize(node.asString());
    }

    /** Line breaks and runs of spaces depend on the YAML style, so the texts are compared without them. */
    private static String normalize(String text) {
        return text.replaceAll("\\s+", " ").trim();
    }

    // ---- canonical form for the "unchanged" check ----

    /**
     * A text form of the tree that does not depend on the YAML style: object keys sorted, arrays in order, each scalar with
     * its type. Numbers are compared by value. A \r\n in a string counts as \n, because a YAML library may write a string
     * with line breaks as a block scalar, which cannot hold a \r.
     */
    private static String canonical(JsonNode node) {
        StringBuilder out = new StringBuilder();
        canonical(node, out);
        return out.toString();
    }

    private static void canonical(JsonNode node, StringBuilder out) {
        if (node.isObject()) {
            Map<String, JsonNode> sorted = new TreeMap<>();
            node.properties().forEach(e -> sorted.put(e.getKey(), e.getValue()));
            out.append('{');
            sorted.forEach((key, value) -> {
                string(key, out);
                out.append(':');
                canonical(value, out);
                out.append(',');
            });
            out.append('}');
        } else if (node.isArray()) {
            out.append('[');
            node.forEach(e -> {
                canonical(e, out);
                out.append(',');
            });
            out.append(']');
        } else if (node.isNumber()) {
            out.append("n:").append(node.decimalValue().stripTrailingZeros().toPlainString());
        } else if (node.isBoolean()) {
            out.append("b:").append(node.booleanValue());
        } else if (node.isNull() || node.isMissingNode()) {
            out.append("null");
        } else {
            out.append("s:");
            string(node.asString(), out);
        }
    }

    private static void string(String value, StringBuilder out) {
        String text = value.replace("\r\n", "\n").replace('\r', '\n');
        out.append('"');
        for (char c : text.toCharArray()) {
            if (c == '"' || c == '\\') {
                out.append('\\').append(c);
            } else if (c < 0x20) {
                out.append(String.format("\\u%04x", (int) c));
            } else {
                out.append(c);
            }
        }
        out.append('"');
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

}
