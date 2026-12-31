// Copyright 2026 the jaxrs-twirp authors
// SPDX-License-Identifier: Apache-2.0

package com.dennyac.twirp.dropwizard;

import com.dennyac.twirp.TwirpClients;
import com.dennyac.twirp.TwirpJson;
import com.dennyac.twirp.TwirpMediaTypes;
import com.dennyac.twirp.codec.ProtobufJsonMessageBodyReader;
import com.dennyac.twirp.codec.ProtobufJsonMessageBodyWriter;
import com.google.protobuf.TypeRegistry;
import com.google.protobuf.util.JsonFormat;
import io.dropwizard.client.JerseyClientBuilder;
import io.dropwizard.client.JerseyClientConfiguration;
import io.dropwizard.core.setup.Environment;
import jakarta.ws.rs.client.Client;
import jakarta.ws.rs.client.WebTarget;
import jakarta.ws.rs.core.MediaType;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Fluent helper that turns a base URI plus an HTTP client into a ready-to-use
 * generated Twirp client, so callers don't have to hand-wire a {@code WebTarget}.
 *
 * <p>Every generated {@code <Service>Client} already accepts a
 * {@code jakarta.ws.rs.client.WebTarget} directly — that constructor is the
 * low-level escape hatch (bring your own JAX-RS client, point it at any root,
 * inject a test target, run outside Dropwizard). This builder is sugar on top:
 * it owns the two fiddly steps — picking the wire format and resolving the root
 * {@code WebTarget} from a managed client — and hands the result to the
 * generated constructor.
 *
 * <p>Pass the generated client's two-arg constructor as the {@link ClientFactory}
 * (a {@code WebTarget, String -> Client} reference):
 *
 * <pre>{@code
 * HaberdasherClient hats = TwirpClientBuilder.forService(HaberdasherClient::new)
 *         .using(environment, configuration)        // managed dropwizard-client
 *         .baseUri("https://hats.prod.internal")
 *         .json()                                   // or .protobuf() (default)
 *         .clientName("haberdasher")                // names the client for metrics
 *         .build();
 * }</pre>
 *
 * <p>If you already have a {@code jakarta.ws.rs.client.Client} (for example a
 * single {@code JerseyClient} shared across several service stubs) use the
 * {@link #using(Client)} overload instead — the builder will not create or own
 * a second client in that case:
 *
 * <pre>{@code
 * HaberdasherClient hats = TwirpClientBuilder.forService(HaberdasherClient::new)
 *         .using(sharedJerseyClient)
 *         .baseUri("https://hats.prod.internal")
 *         .build();
 * }</pre>
 *
 * <p><strong>Dependency note:</strong> the {@link #using(Environment,
 * JerseyClientConfiguration)} overload builds a managed client via
 * {@code dropwizard-client}, which the runtime declares as an <em>optional</em>
 * dependency. Add {@code io.dropwizard:dropwizard-client} to your module to use
 * it. The {@link #using(Client)} overload only needs the JAX-RS API and works
 * without {@code dropwizard-client} on the classpath.
 *
 * @param <T> the generated client type produced by {@link #build()}
 */
public final class TwirpClientBuilder<T> {

    /**
     * The {@code (WebTarget, String) -> T} seam used to hand the resolved root
     * target and wire content type to a generated client constructor. Every
     * generated {@code <Service>Client} has a matching two-arg constructor, so
     * {@code SomeClient::new} satisfies this interface directly.
     */
    @FunctionalInterface
    public interface ClientFactory<T> {
        T create(WebTarget baseTarget, String contentType);
    }

    private static final AtomicLong DEFAULT_NAME_SEQUENCE = new AtomicLong();

    private final ClientFactory<T> factory;

    private String contentType = TwirpMediaTypes.APPLICATION_PROTOBUF;
    private String baseUri;
    private String clientName;
    private JsonFormat.Printer jsonPrinter;
    private JsonFormat.Parser jsonParser;
    private TypeRegistry typeRegistry;

    // Exactly one client source is used by build(): a caller-supplied client
    // wins; otherwise an environment + configuration pair builds a managed one.
    private Client client;
    private Environment environment;
    private JerseyClientConfiguration configuration;

    private TwirpClientBuilder(ClientFactory<T> factory) {
        this.factory = Objects.requireNonNull(factory, "factory");
    }

    /**
     * Start a builder for a generated client, supplied as a constructor
     * reference (for example {@code HaberdasherClient::new}).
     */
    public static <T> TwirpClientBuilder<T> forService(ClientFactory<T> factory) {
        return new TwirpClientBuilder<>(factory);
    }

    /**
     * Use an existing JAX-RS {@code Client}. The builder will derive the root
     * {@code WebTarget} from it but will not manage its lifecycle — closing it
     * remains the caller's (or Dropwizard's) responsibility. Prefer this when
     * one managed client backs several service stubs.
     */
    public TwirpClientBuilder<T> using(Client client) {
        this.client = Objects.requireNonNull(client, "client");
        return this;
    }

    /**
     * Build a managed JAX-RS client from the application {@code Environment} and
     * a {@code JerseyClientConfiguration}. The created client is registered with
     * Dropwizard for metrics and lifecycle management.
     *
     * <p>Dropwizard gzips request bodies by default. Call
     * {@code configuration.setGzipEnabledForRequests(false)} for servers that
     * don't decompress them, such as Twirp's Go server.
     *
     * <p>Requires {@code io.dropwizard:dropwizard-client} on the classpath.
     */
    public TwirpClientBuilder<T> using(Environment environment, JerseyClientConfiguration configuration) {
        this.environment = Objects.requireNonNull(environment, "environment");
        this.configuration = Objects.requireNonNull(configuration, "configuration");
        return this;
    }

    /** The root URI of the remote application (scheme + host + port, no Twirp path). */
    public TwirpClientBuilder<T> baseUri(String baseUri) {
        this.baseUri = Objects.requireNonNull(baseUri, "baseUri");
        return this;
    }

    /** Use {@code application/protobuf} as the wire format. This is the default. */
    public TwirpClientBuilder<T> protobuf() {
        this.contentType = TwirpMediaTypes.APPLICATION_PROTOBUF;
        return this;
    }

    /** Use {@code application/json} as the wire format. */
    public TwirpClientBuilder<T> json() {
        this.contentType = TwirpMediaTypes.APPLICATION_JSON;
        return this;
    }

    /**
     * Use an explicit wire content type — one of
     * {@link TwirpMediaTypes#APPLICATION_PROTOBUF} or
     * {@link TwirpMediaTypes#APPLICATION_JSON}.
     */
    public TwirpClientBuilder<T> contentType(String contentType) {
        this.contentType = Objects.requireNonNull(contentType, "contentType");
        return this;
    }

    /**
     * Customize the protobuf JSON printer used for outbound
     * {@code application/json} requests. When unset,
     * {@link TwirpJson#defaultPrinter()} is used.
     */
    public TwirpClientBuilder<T> jsonPrinter(JsonFormat.Printer printer) {
        this.jsonPrinter = Objects.requireNonNull(printer, "printer");
        return this;
    }

    /**
     * Customize the protobuf JSON parser used for inbound
     * {@code application/json} responses. When unset,
     * {@link TwirpJson#defaultParser()} is used.
     */
    public TwirpClientBuilder<T> jsonParser(JsonFormat.Parser parser) {
        this.jsonParser = Objects.requireNonNull(parser, "parser");
        return this;
    }

    /**
     * Register a {@link TypeRegistry} so that messages embedding a
     * {@code google.protobuf.Any} can be serialized to and parsed from JSON.
     * The registry is applied to both the printer and the parser at
     * {@link #build} time, preserving their other settings.
     *
     * <p>Only needed for the JSON wire format — binary protobuf carries the
     * {@code Any} type URL inline and needs no registry. Do not combine this
     * with a custom {@link #jsonPrinter}/{@link #jsonParser} that already has
     * a registry of its own; supply the registry through exactly one path.
     */
    public TwirpClientBuilder<T> typeRegistry(TypeRegistry registry) {
        this.typeRegistry = Objects.requireNonNull(registry, "registry");
        return this;
    }

    /**
     * Name used when this builder creates a managed client via
     * {@link #using(Environment, JerseyClientConfiguration)}; surfaces in
     * Dropwizard client metrics and thread names. Must be unique per managed
     * client — if you set explicit names for several stubs in one
     * {@code Environment}, give each a distinct name. When unset, a unique
     * monotonic name ({@code twirp-client-<n>}) is generated per client.
     * Ignored when an existing client is supplied through {@link #using(Client)}.
     */
    public TwirpClientBuilder<T> clientName(String clientName) {
        this.clientName = Objects.requireNonNull(clientName, "clientName");
        return this;
    }

    /**
     * Resolve the root {@code WebTarget} and construct the generated client.
     *
     * @throws NullPointerException     if {@link #baseUri(String)} was never set
     * @throws IllegalArgumentException if {@link #contentType(String)} is not a
     *                                  supported Twirp media type or if a
     *                                  {@link TypeRegistry} is supplied both on
     *                                  the builder and on a custom JSON codec
     * @throws IllegalStateException    if no client source was configured via a
     *                                  {@code using(...)} overload, or if custom
     *                                  JSON configuration is requested on a
     *                                  caller-supplied {@code Client} that
     *                                  already has Twirp JSON providers
     *                                  registered
     */
    public T build() {
        Objects.requireNonNull(baseUri, "baseUri must be set before build()");
        validateContentType(contentType);
        if (jsonPrinter == null && jsonParser == null && typeRegistry == null) {
            return factory.create(resolveClient().target(baseUri), contentType);
        }
        JsonFormat.Printer printer = Objects.requireNonNullElseGet(jsonPrinter, TwirpJson::defaultPrinter);
        JsonFormat.Parser parser = Objects.requireNonNullElseGet(jsonParser, TwirpJson::defaultParser);
        if (typeRegistry != null) {
            printer = printer.usingTypeRegistry(typeRegistry);
            parser = parser.usingTypeRegistry(typeRegistry);
        }
        if (client != null && (client.getConfiguration().isRegistered(ProtobufJsonMessageBodyReader.class)
                || client.getConfiguration().isRegistered(ProtobufJsonMessageBodyWriter.class))) {
            throw new IllegalStateException(
                    "Cannot apply custom JSON configuration to a Client that already has "
                            + "Twirp JSON providers registered; pass a Client without Twirp JSON "
                            + "providers or configure them on the Client directly");
        }
        WebTarget root = resolveClient().target(baseUri);
        TwirpClients.registerProviders(root, printer, parser);
        return factory.create(root, contentType);
    }

    private static void validateContentType(String contentType) {
        MediaType parsed = MediaType.valueOf(contentType);
        if (parsed.isWildcardType() || parsed.isWildcardSubtype()
                || (!TwirpMediaTypes.APPLICATION_PROTOBUF_TYPE.isCompatible(parsed)
                        && !TwirpMediaTypes.APPLICATION_JSON_TYPE.isCompatible(parsed))) {
            throw new IllegalArgumentException(
                    "Unsupported Twirp content type '" + contentType + "': expected "
                            + TwirpMediaTypes.APPLICATION_PROTOBUF + " or "
                            + TwirpMediaTypes.APPLICATION_JSON);
        }
    }

    private Client resolveClient() {
        if (client != null) {
            return client;
        }
        if (environment != null && configuration != null) {
            return new JerseyClientBuilder(environment).using(configuration).build(resolveClientName());
        }
        throw new IllegalStateException(
                "No HTTP client configured: call using(Client) or "
                        + "using(Environment, JerseyClientConfiguration) before build()");
    }

    /**
     * The Dropwizard client name must be unique per managed client. When the
     * caller doesn't set one, generate a monotonic name so multiple stubs never
     * collide on Dropwizard metric names and raw baseUri values are never
     * embedded in metrics, thread names, or User-Agent headers.
     */
    private String resolveClientName() {
        return Objects.requireNonNullElseGet(
                clientName, () -> "twirp-client-" + DEFAULT_NAME_SEQUENCE.incrementAndGet());
    }
}
