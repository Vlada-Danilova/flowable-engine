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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

/**
 * Checks docs/openapi/variable-instances-api.yaml, the OpenAPI specification of the variable instance endpoints of
 * VariableInstanceCollectionResource, VariableInstanceQueryResource and VariableInstanceDataResource, against the code.
 * The controllers are documented with the Swagger 2 annotations of io.swagger.annotations only: the texts, the query
 * parameters, the status codes and the security come from @ApiOperation, @ApiImplicitParams, @ApiResponses and @Api.
 */
class VariableInstancesApiSpecTest {

    private static final String SPEC = "docs/openapi/variable-instances-api.yaml";

    private static final String LIST = "/runtime/variable-instances";
    private static final String QUERY = "/query/variable-instances";
    private static final String DATA = "/runtime/variable-instances/{}/data";

    private static final String WRONG_FORMAT = "Indicates an parameter was passed in the wrong format. The status-message contains additional information.";

    // The status codes that the code can answer besides the documented ones: 401 from the basic authentication of
    // flowable-app-rest, and 403, 415 and 500 from BaseExceptionHandlerAdvice (FlowableForbiddenException from a
    // BpmnRestApiInterceptor, FlowableContentNotSupportedException for a serializable variable, any other exception).
    private static final Set<String> UNDOCUMENTED_CODES = Set.of("401", "403", "415", "500", "default");

    private static JsonNode spec;

    @BeforeAll
    static void loadSpec() throws IOException {
        spec = new YAMLMapper().readTree(Files.readString(findSpec()));
    }

    @Test
    void isOpenApi31() {
        assertThat(spec.path("openapi").asString()).startsWith("3.1");
    }

    @Test
    void coversExactlyTheRequestedOperations() {
        assertThat(operations()).containsExactlyInAnyOrder("GET " + LIST, "POST " + QUERY, "GET " + DATA);
    }

    @Test
    void allReferencesResolve() {
        assertReferencesResolve(spec);
    }

    @Test
    void infoAndServersComeFromTheSwaggerMavenPluginConfiguration() {
        // flowable-app-rest/pom.xml, the apiSource of org.flowable.rest.service.api: <title>, <version> and
        // <basePath>/flowable-rest/service</basePath>. The paths of the controllers are relative to that base path
        // (server.servlet.context-path=/flowable-rest, flowable.process.servlet.path=/service).
        assertThat(spec.path("info").path("title").asString()).isEqualTo("Flowable REST API");
        assertThat(spec.path("info").path("version").asString()).isEqualTo("v1");
        List<String> servers = new ArrayList<>();
        spec.path("servers").forEach(s -> servers.add(s.path("url").asString()));
        assertThat(servers).as("servers").isNotEmpty()
                .allSatisfy(url -> assertThat(url).as("server url").endsWith("/flowable-rest/service"));
    }

    @Test
    void summariesAndDescriptionsComeFromTheApiOperationAnnotations() {
        // @ApiOperation: value is the summary, notes the description.
        assertThat(text(operation("GET", LIST).path("summary"))).isEqualTo("List of variable instances");
        assertThat(text(operation("POST", QUERY).path("summary"))).isEqualTo("Query for variable instances");
        assertThat(text(operation("GET", DATA).path("summary"))).isEqualTo("Get the binary data for a variable instance");

        assertThat(text(operation("GET", LIST).path("description"))).isEqualTo(normalize(
                "For all 'Like' parameters the '%' wildcard character must be URL-encoded as '%25' "
                        + "(for example '?nameLike=acme%25' to match names starting with 'acme')."));
        // The notes are a concatenation of two literals; 'request-uri’s' has a typographic apostrophe in the source.
        assertThat(text(operation("POST", QUERY).path("description"))).isEqualTo(normalize(
                "All supported JSON parameter fields allowed are exactly the same as the parameters found for getting a collection of variable instances,"
                        + " but passed in as JSON-body arguments rather than URL-parameters to allow for more advanced querying and preventing errors with request-uri’s that are too long."));
        assertThat(text(operation("GET", DATA).path("description"))).isEqualTo(normalize(
                "The response body contains the binary value of the variable. When the variable is of type binary, the content-type of the response is set to "
                        + "application/octet-stream, regardless of the content of the variable or the request accept-type header. "
                        + "In case of serializable, application/x-java-serialized-object is used as content-type."));
    }

    @Test
    void operationIdsComeFromTheNicknames() {
        assertThat(operation("GET", LIST).path("operationId").asString()).isEqualTo("listVariableInstances");
        assertThat(operation("GET", DATA).path("operationId").asString()).isEqualTo("getVariableInstanceData");
        // queryVariableInstances has no nickname, so the code does not fix its operation id; it must only be unique.
        List<String> ids = new ArrayList<>();
        for (String op : List.of("GET " + LIST, "POST " + QUERY, "GET " + DATA)) {
            JsonNode id = operation(op.substring(0, op.indexOf(' ')), op.substring(op.indexOf(' ') + 1)).path("operationId");
            if (id.isString()) {
                ids.add(id.asString());
            }
        }
        assertThat(ids).as("operation ids").doesNotHaveDuplicates();
    }

    @Test
    void tagsAreThoseOfTheApiOperationAnnotations() {
        // The tags of @ApiOperation replace the class-level @Api(tags = "Runtime") in the Swagger 2 generator of Flowable
        // (kongchen swagger-maven-plugin): in docs/public-api/references/swagger/process/flowable-swagger-process.yaml,
        // DELETE /runtime/tasks/{taskId}/variables of TaskVariableCollectionResource (@Api tags "Task Variables",
        // @ApiOperation tags "Tasks") has only the tag "Tasks".
        assertThat(tags(operation("GET", LIST))).as("tags of GET " + LIST).containsExactlyInAnyOrder("History");
        assertThat(tags(operation("POST", QUERY))).as("tags of POST " + QUERY).containsExactlyInAnyOrder("History", "Query");
        assertThat(tags(operation("GET", DATA))).as("tags of GET " + DATA).containsExactlyInAnyOrder("Runtime");
    }

    @Test
    void everyOperationRequiresHttpBasicAuthentication() {
        // @Api(authorizations = @Authorization("basicAuth")) on each class; flowable-app-rest/pom.xml defines the
        // securityDefinition basicAuth with <type>basic</type>. The scheme name is free.
        for (String op : List.of("GET " + LIST, "POST " + QUERY, "GET " + DATA)) {
            JsonNode operation = operation(op.substring(0, op.indexOf(' ')), op.substring(op.indexOf(' ') + 1));
            JsonNode security = operation.has("security") ? operation.path("security") : spec.path("security");
            assertThat(security.isArray() && !security.isEmpty()).as("security of " + op).isTrue();
            security.forEach(requirement -> {
                assertThat(requirement.properties()).as("a security requirement of " + op + " that is not anonymous").isNotEmpty();
                requirement.properties().forEach(e -> {
                    JsonNode scheme = resolve(spec.path("components").path("securitySchemes").path(e.getKey()));
                    assertThat(scheme.isObject()).as("security scheme " + e.getKey() + " in components").isTrue();
                    assertThat(scheme.path("type").asString()).as("type of " + e.getKey()).isEqualTo("http");
                    assertThat(scheme.path("scheme").asString()).as("scheme of " + e.getKey()).isEqualToIgnoringCase("basic");
                });
            });
        }
    }

    @Test
    void listHasTheImplicitQueryParameters() {
        JsonNode op = operation("GET", LIST);
        Set<String> names = parameterNames(op);
        // The handler takes @ApiParam(hidden = true) @RequestParam Map<String, String> allRequestParams: the map is not a
        // parameter, the parameters are the @ApiImplicitParams. The handler also reads 'executionId' from the map, which
        // the annotations do not list, so the specification may have it or not.
        assertThat(names).as("query parameters of GET " + LIST).doesNotContain("allRequestParams");
        List<String> documented = List.of("processInstanceId", "taskId", "excludeTaskVariables", "excludeLocalVariables",
                "variableName", "variableNameLike", "sort", "order", "start", "size");
        assertThat(names).containsAll(documented);
        Set<String> allowed = new HashSet<>(documented);
        allowed.add("executionId");
        assertThat(names).as("parameters of GET " + LIST + " beyond the implicit ones and executionId").isSubsetOf(allowed);

        assertQueryParameter(op, "processInstanceId", "string", "The process instance id of the variable instance.");
        assertQueryParameter(op, "taskId", "string", "The task id of the variable instance.");
        assertQueryParameter(op, "excludeTaskVariables", "boolean", "Indication to exclude the task variables from the result.");
        assertQueryParameter(op, "excludeLocalVariables", "boolean", "Indication to exclude local variables or not.");
        assertQueryParameter(op, "variableName", "string", "The variable name of the variable instance.");
        assertQueryParameter(op, "variableNameLike", "string", "The variable name using the like operator for the variable instance.");
        assertQueryParameter(op, "sort", "string", "The field to sort by. Defaults to 'variableName'.");
        assertQueryParameter(op, "order", "string", "The sort order, either 'asc' or 'desc'. Defaults to 'asc'.");
        assertQueryParameter(op, "start", "integer", "Index of the first row to fetch. Defaults to 0.");
        assertQueryParameter(op, "size", "integer", "Number of rows to fetch, starting from start. Defaults to 10.");
        if (names.contains("executionId")) {
            JsonNode executionId = parameter(op, "executionId", "query");
            assertThat(executionId.path("required").asBoolean(false)).as("executionId is optional").isFalse();
            assertThat(types(executionId.path("schema"))).as("executionId").contains("string");
        }

        // allowableValues = "processInstanceId,variableName", the keys of allowedSortProperties of VariableInstanceBaseResource.
        assertThat(enumOf(parameter(op, "sort", "query").path("schema"))).as("enum of sort")
                .containsExactlyInAnyOrder("processInstanceId", "variableName");
        // 'order' has no allowableValues; PaginateListUtil accepts only 'asc' and 'desc', so an enum may list them.
        List<String> order = enumOf(parameter(op, "order", "query").path("schema"));
        if (!order.isEmpty()) {
            assertThat(order).as("enum of order").containsExactlyInAnyOrder("asc", "desc");
        }

        // The implicit parameters have no defaultValue; a default, if given, must be the one of PaginateListUtil and
        // getQueryResponse(..., "variableName", ...).
        assertDefault(op, "sort", "variableName");
        assertDefault(op, "order", "asc");
        assertDefault(op, "start", "0");
        assertDefault(op, "size", "10");
    }

    @Test
    void queryTakesAVariableInstanceQueryRequest() {
        JsonNode op = operation("POST", QUERY);
        // The Map<String, String> is hidden; PaginateListUtil only falls back to the URL for start, size, sort and order.
        Set<String> names = parameterNames(op);
        assertThat(names).as("parameters of POST " + QUERY).doesNotContain("allRequestParams")
                .isSubsetOf("start", "size", "sort", "order");
        parameters(op).forEach(p -> assertThat(p.path("in").asString()).as("parameter " + p.path("name").asString()).isEqualTo("query"));

        // @RequestBody has required = true by default.
        JsonNode body = resolve(op.path("requestBody"));
        assertThat(body.path("required").asBoolean(false)).as("the request body is required").isTrue();
        JsonNode request = jsonSchema(body.path("content"));
        Map<String, JsonNode> props = properties(request);
        // VariableInstanceQueryRequest and its superclass PaginateRequest.
        assertThat(props).containsOnlyKeys("excludeTaskVariables", "taskId", "executionId", "processInstanceId", "variableName",
                "variableNameLike", "excludeLocalVariables", "variables", "start", "size", "sort", "order");
        for (String name : List.of("excludeTaskVariables", "excludeLocalVariables")) {
            assertThat(types(props.get(name))).as(name).contains("boolean");
        }
        for (String name : List.of("taskId", "executionId", "processInstanceId", "variableName", "variableNameLike", "sort", "order")) {
            assertThat(types(props.get(name))).as(name).contains("string");
        }
        for (String name : List.of("start", "size")) {
            assertThat(types(props.get(name))).as(name).contains("integer");
        }
        // @ApiImplicitParam(name = "sort", paramType = "body", allowableValues = "processInstanceId,variableName").
        assertThat(enumOf(props.get("sort"))).as("enum of the body property sort").containsExactlyInAnyOrder("processInstanceId", "variableName");

        assertThat(types(props.get("variables"))).as("variables").contains("array");
        Map<String, JsonNode> variable = properties(resolve(props.get("variables")).path("items"));
        // getVariableOperation() is @ApiModelProperty(hidden = true) and has no setter: it is not a property.
        assertThat(variable).as("QueryVariable").containsOnlyKeys("name", "operation", "value", "type");
        assertThat(types(variable.get("name"))).as("QueryVariable.name").contains("string");
        assertThat(types(variable.get("type"))).as("QueryVariable.type").contains("string");
        assertThat(types(variable.get("operation"))).as("QueryVariable.operation").contains("string");
        // The allowableValues of setOperation are the friendly names of QueryVariableOperation. addVariables of
        // VariableInstanceBaseResource supports only 'equals', so the specification may also restrict the enum to it.
        List<String> operations = enumOf(variable.get("operation"));
        if (!operations.equals(List.of("equals"))) {
            assertThat(operations).as("enum of QueryVariable.operation").containsExactlyInAnyOrder("equals", "notEquals",
                    "equalsIgnoreCase", "notEqualsIgnoreCase", "like", "likeIgnoreCase", "greaterThan", "greaterThanOrEquals",
                    "lessThan", "lessThanOrEquals", "exists", "notExists");
        }
    }

    @Test
    void listAndQueryReturnADataResponseOfVariableInstances() {
        for (String op : List.of("GET " + LIST, "POST " + QUERY)) {
            JsonNode operation = operation(op.substring(0, op.indexOf(' ')), op.substring(op.indexOf(' ') + 1));
            // produces = "application/json"
            JsonNode content = resolve(operation.path("responses").path("200")).path("content");
            assertThat(fieldNames(content)).as("media types of the 200 response of " + op).containsExactly("application/json");
            assertDataResponse(content.path("application/json").path("schema"), op);
        }
    }

    @Test
    void dataReturnsTheBinaryValueOfTheVariable() {
        JsonNode op = operation("GET", DATA);
        // HttpServletResponse is not a request parameter; the path variable is varInstanceId, its name is free.
        assertThat(parameters(op)).as("parameters of GET " + DATA).hasSize(1);
        JsonNode id = pathParameter(op);
        assertThat(id.path("required").asBoolean()).isTrue();
        assertThat(types(id.path("schema"))).contains("string");

        // The handler returns byte[] and sets the content type to application/octet-stream for a binary variable and to
        // application/x-java-serialized-object for a serializable one.
        JsonNode content = resolve(op.path("responses").path("200")).path("content");
        assertThat(fieldNames(content)).as("media types of the 200 response of GET " + DATA).contains("application/octet-stream")
                .isSubsetOf("application/octet-stream", "application/x-java-serialized-object");
        content.properties().forEach(media -> {
            JsonNode schema = resolve(media.getValue().path("schema"));
            String where = "schema of " + media.getKey();
            if (schema.isMissingNode() || schema.isEmpty()) {
                return;
            }
            // Raw bytes: not a JSON array of bytes, not a base64 text.
            assertThat(types(schema)).as(where).containsExactly("string");
            assertThat(schema.path("format").asString("")).as("format of " + where).isIn("", "binary");
            assertThat(schema.path("contentEncoding").asString("")).as("contentEncoding of " + where).isEmpty();
        });
    }

    @Test
    void statusCodesAndMessagesComeFromTheApiResponsesAnnotations() {
        assertResponses(operation("GET", LIST), Map.of(
                "200", "Indicates that variable instances could be queried.",
                "400", WRONG_FORMAT));
        assertResponses(operation("POST", QUERY), Map.of(
                "200", "Indicates request was successful and the tasks are returned",
                "400", WRONG_FORMAT));
        assertResponses(operation("GET", DATA), Map.of(
                "200", "Indicates the variable instance was found and the requested variable data is returned.",
                "404", "Indicates the requested variable instance was not found or the variable instance does not have a variable with the given name "
                        + "or the variable does not have a binary stream available. Status message provides additional information."));
    }

    private static void assertDataResponse(JsonNode schema, String op) {
        Map<String, JsonNode> page = properties(schema);
        // DataResponse<T>: getData, getTotal, getStart, getSort, getOrder, getSize.
        assertThat(page).as("DataResponse of " + op).containsOnlyKeys("data", "total", "start", "sort", "order", "size");
        assertThat(types(page.get("total"))).as("total").contains("integer");
        assertThat(types(page.get("start"))).as("start").contains("integer");
        assertThat(types(page.get("size"))).as("size").contains("integer");
        assertThat(types(page.get("sort"))).as("sort").contains("string");
        assertThat(types(page.get("order"))).as("order").contains("string");
        assertThat(types(page.get("data"))).as("data").contains("array");

        Map<String, JsonNode> instance = properties(resolve(page.get("data")).path("items"));
        assertThat(instance).as("VariableInstanceResponse of " + op)
                .containsOnlyKeys("id", "processInstanceId", "processInstanceUrl", "taskId", "executionId", "variable");
        for (String name : List.of("id", "processInstanceId", "processInstanceUrl", "taskId", "executionId")) {
            assertThat(types(instance.get(name))).as("VariableInstanceResponse." + name).contains("string");
        }

        Map<String, JsonNode> variable = properties(instance.get("variable"));
        // RestVariable and EngineRestVariable; getVariableScope() is @JsonIgnore, the JSON property is getScope().
        assertThat(variable).as("RestVariable of " + op).containsOnlyKeys("name", "type", "value", "valueUrl", "valueUnresolvable", "scope");
        for (String name : List.of("name", "type", "valueUrl", "scope")) {
            assertThat(types(variable.get(name))).as("RestVariable." + name).contains("string");
        }
        assertThat(types(variable.get("valueUnresolvable"))).as("RestVariable.valueUnresolvable").contains("boolean");
        // getScope() returns the lower-case name of RestVariableScope.
        List<String> scope = enumOf(variable.get("scope"));
        if (!scope.isEmpty()) {
            assertThat(scope).as("enum of RestVariable.scope").containsExactlyInAnyOrder("local", "global");
        }
        // The value of @ApiModelProperty is the description; its notes ("Currently not in use" in Swagger 2) may follow it.
        assertDescriptionStartsWith(variable.get("name"), "RestVariable.name", "Name of the variable");
        assertDescriptionStartsWith(variable.get("type"), "RestVariable.type", "Type of the variable.");
        assertDescriptionStartsWith(variable.get("value"), "RestVariable.value", "Value of the variable.");
        assertDescriptionStartsWith(variable.get("valueUnresolvable"), "RestVariable.valueUnresolvable",
                "Whether the value of the variable could not be resolved, e.g. because its serialized value can no longer be read.");
    }

    private static void assertDescriptionStartsWith(JsonNode schema, String where, String expected) {
        assertThat(text(schema.path("description"))).as("description of " + where).startsWith(normalize(expected));
    }

    private static void assertQueryParameter(JsonNode op, String name, String type, String description) {
        JsonNode p = parameter(op, name, "query");
        // @ApiImplicitParam has required = false by default.
        assertThat(p.path("required").asBoolean(false)).as(name + " is optional").isFalse();
        assertThat(types(p.path("schema"))).as("type of " + name).contains(type);
        assertThat(text(p.path("description"))).as("description of " + name).isEqualTo(normalize(description));
    }

    private static void assertDefault(JsonNode op, String name, String expected) {
        JsonNode value = resolve(parameter(op, name, "query").path("schema")).path("default");
        if (!value.isMissingNode()) {
            assertThat(value.asString()).as("default of " + name).isEqualTo(expected);
        }
    }

    /** The documented status codes with their messages; other codes only from UNDOCUMENTED_CODES. */
    private static void assertResponses(JsonNode op, Map<String, String> expected) {
        String id = op.path("summary").asString();
        JsonNode responses = op.path("responses");
        Set<String> codes = fieldNames(responses);
        assertThat(codes).as("status codes of '" + id + "'").containsAll(expected.keySet());
        Set<String> allowed = new HashSet<>(expected.keySet());
        allowed.addAll(UNDOCUMENTED_CODES);
        assertThat(codes).as("status codes of '" + id + "' that the code cannot answer").isSubsetOf(allowed);
        expected.forEach((code, message) -> assertThat(text(resolve(responses.path(code)).path("description")))
                .as("description of the " + code + " response of '" + id + "'").isEqualTo(normalize(message)));
    }

    private static Set<String> tags(JsonNode op) {
        Set<String> result = new HashSet<>();
        op.path("tags").forEach(t -> result.add(t.asString()));
        return result;
    }

    // ---- OpenAPI document helpers ----

    private static final Set<String> HTTP_METHODS = Set.of("get", "put", "post", "delete", "patch", "head", "options", "trace");

    private static Path findSpec() {
        for (Path dir = Path.of("").toAbsolutePath(); dir != null; dir = dir.getParent()) {
            Path candidate = dir.resolve(SPEC);
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
        }
        return fail("The specification file " + SPEC + " was not found in the project root");
    }

    /** "METHOD /path" of every operation, with each path variable written as {}. */
    private static Set<String> operations() {
        Set<String> result = new TreeSet<>();
        spec.path("paths").properties().forEach(path -> path.getValue().properties().forEach(op -> {
            if (HTTP_METHODS.contains(op.getKey())) {
                result.add(op.getKey().toUpperCase() + " " + normalizePath(path.getKey()));
            }
        }));
        return result;
    }

    private static String normalizePath(String path) {
        return path.replaceAll("\\{[^}]*}", "{}");
    }

    private static JsonNode pathItem(String path) {
        for (Map.Entry<String, JsonNode> entry : spec.path("paths").properties()) {
            if (normalizePath(entry.getKey()).equals(path)) {
                return resolve(entry.getValue());
            }
        }
        return fail("No path " + path + " in the specification");
    }

    private static JsonNode operation(String method, String path) {
        JsonNode op = pathItem(path).path(method.toLowerCase());
        assertThat(op.isObject()).as(method + " " + path + " is in the specification").isTrue();
        return op;
    }

    /** The parameters of the operation and of its path item, with $ref resolved. */
    private static List<JsonNode> parameters(JsonNode op) {
        List<JsonNode> result = new ArrayList<>();
        op.path("parameters").forEach(p -> result.add(resolve(p)));
        spec.path("paths").forEach(item -> resolve(item).properties().forEach(e -> {
            if (e.getValue() == op) {
                resolve(item).path("parameters").forEach(p -> {
                    JsonNode resolved = resolve(p);
                    boolean overridden = result.stream().anyMatch(r -> r.path("name").equals(resolved.path("name"))
                            && r.path("in").equals(resolved.path("in")));
                    if (!overridden) {
                        result.add(resolved);
                    }
                });
            }
        }));
        return result;
    }

    private static Set<String> parameterNames(JsonNode op) {
        Set<String> names = new HashSet<>();
        parameters(op).forEach(p -> names.add(p.path("name").asString()));
        return names;
    }

    private static JsonNode parameter(JsonNode op, String name, String in) {
        return parameters(op).stream()
                .filter(p -> name.equals(p.path("name").asString()) && in.equals(p.path("in").asString()))
                .findFirst()
                .orElseGet(() -> fail("No " + in + " parameter " + name + " in '" + op.path("summary").asString() + "'"));
    }

    /** The only path parameter of the operation, whatever its name. */
    private static JsonNode pathParameter(JsonNode op) {
        List<JsonNode> path = parameters(op).stream().filter(p -> "path".equals(p.path("in").asString())).toList();
        assertThat(path).as("path parameters").hasSize(1);
        return path.get(0);
    }

    /** The schema of the application/json media type, or of the only media type. */
    private static JsonNode jsonSchema(JsonNode content) {
        JsonNode media = content.path("application/json");
        if (media.isMissingNode() && content.size() == 1) {
            media = content.properties().iterator().next().getValue();
        }
        assertThat(media.path("schema").isObject()).as("JSON schema in " + content).isTrue();
        return media.path("schema");
    }

    private static Set<String> fieldNames(JsonNode node) {
        Set<String> result = new TreeSet<>();
        node.properties().forEach(e -> result.add(e.getKey()));
        return result;
    }

    private static JsonNode resolve(JsonNode node) {
        int depth = 0;
        while (node != null && node.has("$ref")) {
            String ref = node.get("$ref").asString();
            assertThat(ref).as("local reference").startsWith("#/");
            node = spec.at(ref.substring(1));
            assertThat(node.isMissingNode()).as("target of " + ref).isFalse();
            assertThat(++depth).as("reference chain of " + ref).isLessThan(20);
        }
        return unwrapNullable(node);
    }

    /** An OpenAPI 3.1 nullable wrapper, oneOf or anyOf of one schema and {type: 'null'}, is that schema. */
    private static JsonNode unwrapNullable(JsonNode node) {
        for (String composition : List.of("oneOf", "anyOf")) {
            JsonNode parts = node.path(composition);
            if (parts.isArray() && parts.size() == 2) {
                for (int i = 0; i < 2; i++) {
                    if ("null".equals(parts.get(1 - i).path("type").asString()) && !"null".equals(parts.get(i).path("type").asString())) {
                        return resolve(parts.get(i));
                    }
                }
            }
        }
        return node;
    }

    /** The properties of a schema, merged over allOf, with each property schema resolved. */
    private static Map<String, JsonNode> properties(JsonNode schema) {
        Map<String, JsonNode> result = new LinkedHashMap<>();
        JsonNode resolved = resolve(schema);
        resolved.path("allOf").forEach(part -> result.putAll(properties(part)));
        resolved.path("properties").properties().forEach(e -> result.put(e.getKey(), resolve(e.getValue())));
        return result;
    }

    /** The types of a schema other than 'null': OpenAPI 3.1 allows a list, such as [string, "null"]. */
    private static Set<String> types(JsonNode schema) {
        JsonNode resolved = resolve(schema);
        Set<String> result = new HashSet<>();
        JsonNode type = resolved.path("type");
        if (type.isArray()) {
            type.forEach(t -> result.add(t.asString()));
        } else if (type.isString()) {
            result.add(type.asString());
        }
        resolved.path("allOf").forEach(part -> result.addAll(types(part)));
        result.remove("null");
        return result;
    }

    /** The enum values of a schema other than null, merged over allOf. */
    private static List<String> enumOf(JsonNode schema) {
        JsonNode resolved = resolve(schema);
        List<String> result = new ArrayList<>();
        resolved.path("enum").forEach(v -> {
            if (!v.isNull()) {
                result.add(v.asString());
            }
        });
        if (result.isEmpty()) {
            resolved.path("allOf").forEach(part -> result.addAll(enumOf(part)));
        }
        return result;
    }

    private static void assertReferencesResolve(JsonNode node) {
        if (node.isObject()) {
            if (node.has("$ref")) {
                resolve(node);
            }
            node.forEach(VariableInstancesApiSpecTest::assertReferencesResolve);
        } else if (node.isArray()) {
            node.forEach(VariableInstancesApiSpecTest::assertReferencesResolve);
        }
    }

    private static String text(JsonNode node) {
        return normalize(node.asString(""));
    }

    /** Line breaks and runs of spaces depend on the YAML style, so the texts are compared without them. */
    private static String normalize(String text) {
        return text.replaceAll("\\s+", " ").trim();
    }

}
