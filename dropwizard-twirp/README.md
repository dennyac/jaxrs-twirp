# dropwizard-twirp

The [Dropwizard 5][dropwizard] adapter for [jaxrs-twirp][overview].
`TwirpBundle` registers the core's server feature with Jersey;
`TwirpClientBuilder` connects generated clients to existing or managed
JAX-RS clients. Both classes are in the `com.dennyac.twirp.dropwizard` package.

## Add the dependency

The adapter is published to Maven Central. This is a 0.x release, so APIs may
change between minor versions:

```xml
<dependency>
    <groupId>com.dennyac.twirp</groupId>
    <artifactId>dropwizard-twirp</artifactId>
    <version>0.1.1</version>
</dependency>
```

It includes `jaxrs-twirp-core` transitively.

## Serve a Twirp service

Use the schema, generator setup, and `HaberdasherImpl` from the
[quickstart][quickstart]. Replace its Jakarta REST application registration
with this Dropwizard application:

```java
package com.example.haberdasher;

import com.dennyac.twirp.dropwizard.TwirpBundle;
import io.dropwizard.core.Application;
import io.dropwizard.core.Configuration;
import io.dropwizard.core.setup.Bootstrap;
import io.dropwizard.core.setup.Environment;

public class HatApplication extends Application<Configuration> {
    public static void main(String[] args) throws Exception {
        new HatApplication().run(args);
    }

    @Override
    public void initialize(Bootstrap<Configuration> bootstrap) {
        bootstrap.addBundle(new TwirpBundle<>());
    }

    @Override
    public void run(Configuration configuration, Environment environment) {
        environment.jersey().register(new HaberdasherResource(new HaberdasherImpl()));
    }
}
```

RPC endpoints use the application's existing Jetty connector and Jersey
environment. The [example application][example] provides launch configuration
and `curl` recipes.

## `TwirpBundle`

`TwirpBundle<C extends Configuration>` registers [`TwirpServerFeature`][server]
with `environment.jersey()`. Do not register a second server feature alongside
the bundle.

### JSON printer and parser

The bundle uses the core's [JSON defaults][json]. In `initialize`, customize
them through `jsonPrinter(...)` and `jsonParser(...)`, for example to reject
unknown JSON fields while retaining the default printer:

```java
bootstrap.addBundle(TwirpBundle.builder()
        .jsonParser(JsonFormat.parser())
        .<Configuration>build());
```

`JsonFormat` is `com.google.protobuf.util.JsonFormat`; use your application's
configuration type in place of `Configuration` if it has a custom subclass.

### Non-default URL prefix

If the generator uses `prefix=/rpc`, configure the matching prefix so routing
failures are recognized as Twirp requests:

```java
bootstrap.addBundle(TwirpBundle.builder()
        .pathPrefix("/rpc")
        .<Configuration>build());
```

Use `pathPrefixes("/twirp", "/rpc")` when serving resources with both prefixes.

### Any over JSON

The bundle's `typeRegistry(...)` applies a
`com.google.protobuf.TypeRegistry` to both JSON codecs. For a packed `Hat`:

```java
bootstrap.addBundle(TwirpBundle.builder()
        .typeRegistry(TypeRegistry.newBuilder()
                .add(Hat.getDescriptor())
                .build())
        .<Configuration>build());
```

Supply the registry either here or on custom printer/parser instances, not
both. See [Any over JSON][any-json] for the runtime requirements.

## `TwirpClientBuilder`

Given an existing JAX-RS `Client` named `client`:

```java
Haberdasher remote = TwirpClientBuilder.forService(HaberdasherClient::new)
        .using(client)
        .baseUri("https://hats.example.com")
        .json()
        .build();
```

The caller retains responsibility for that client's lifecycle. Alternatively,
create a Dropwizard-managed client from the `Environment` passed to `run`:

```java
JerseyClientConfiguration configuration = new JerseyClientConfiguration();
configuration.setGzipEnabledForRequests(false);

Haberdasher remote = TwirpClientBuilder.forService(HaberdasherClient::new)
        .using(environment, configuration)
        .baseUri("https://hats.example.com")
        .clientName("haberdasher")
        .build();
```

Dropwizard gzips request bodies by default, which servers that don't decompress
them, including Twirp's Go server, reject as `malformed`. Set
`gzipEnabledForRequests: false` when loading the configuration from YAML, too.

The default format is protobuf; `json()` selects JSON. `baseUri` is the
application's base URL without the Twirp service path. Give each explicitly
named managed client a unique `clientName` within an environment; when omitted,
the builder generates a unique default name (`twirp-client-<n>`) per client.

To customize the client's JSON serialization or handle `google.protobuf.Any`
over JSON, configure `jsonPrinter(...)`, `jsonParser(...)`, or
`typeRegistry(...)` on the builder (matching `TwirpBundle.Builder`):

```java
Haberdasher remote = TwirpClientBuilder.forService(HaberdasherClient::new)
        .using(client)
        .baseUri("https://hats.example.com")
        .json()
        .typeRegistry(TypeRegistry.newBuilder()
                .add(Hat.getDescriptor())
                .build())
        .build();
```

Supply a `TypeRegistry` either through `typeRegistry(...)` or on custom
printer/parser instances, not both. When using `using(Client)` with custom JSON
settings, pass a `Client` that does not already have Twirp JSON providers
registered.

The managed overload uses `io.dropwizard.client.JerseyClientConfiguration`
and requires `dropwizard-client`, an optional dependency of this module.
Add it explicitly when using that overload:

```xml
<dependency>
    <groupId>io.dropwizard</groupId>
    <artifactId>dropwizard-client</artifactId>
    <version>5.0.3</version>
</dependency>
```

To generate a `HaberdasherClient.builder(environment, configuration)` factory,
see the [`clientBuilder` generator option][options]. The standard `WebTarget`
constructors remain available with either setting.

## dropwizard-auth

Generated methods do not declare an `@Auth` parameter. Register
`TwirpAuthFeature` on `environment.jersey()` to bind your authentication filter
to selected proto RPC names. Generate with `context=true` to expose the
authenticated principal and roles to service implementations.

See the core's [request context and auth guide][context] for the API, and the
[example's auth setup][auth-example] for `OAuthCredentialAuthFilter` wiring and
bearer-token requests.

[dropwizard]: https://www.dropwizard.io/
[overview]: https://github.com/dennyac/jaxrs-twirp/blob/main/README.md
[quickstart]: https://github.com/dennyac/jaxrs-twirp/blob/main/README.md#quickstart
[example]: https://github.com/dennyac/jaxrs-twirp/blob/main/dropwizard-twirp-example/README.md
[server]: https://github.com/dennyac/jaxrs-twirp/blob/main/jaxrs-twirp-core/README.md#server-registration
[json]: https://github.com/dennyac/jaxrs-twirp/blob/main/jaxrs-twirp-core/README.md#json-configuration
[any-json]: https://github.com/dennyac/jaxrs-twirp/blob/main/jaxrs-twirp-core/README.md#any-over-json
[options]: https://github.com/dennyac/jaxrs-twirp/blob/main/jaxrs-twirp-protoc/README.md#generator-options
[context]: https://github.com/dennyac/jaxrs-twirp/blob/main/jaxrs-twirp-core/README.md#request-context-and-auth
[auth-example]: https://github.com/dennyac/jaxrs-twirp/blob/main/dropwizard-twirp-example/README.md#request-context-and-auth
