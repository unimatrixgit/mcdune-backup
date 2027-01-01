package com.dunerealms.jarvis;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Fixed native commands; the central domain resolver owns authority and redemption. */
public final class NativeActions implements AutoCloseable {
    public enum Result { COMPLETED, REJECTED, UNAVAILABLE, FAILED, PARTIAL }
    @FunctionalInterface public interface KeyResolver {
        Verified resolve(UUID actor, String keyReference) throws Exception;
    }
    public record Verified(UUID actor, List<List<String>> arguments) {
        public Verified {
            arguments = arguments.stream().map(List::copyOf).toList();
        }
    }
    public record VerifiedFields(UUID actor, Map<String,String> fields) {
        public VerifiedFields { fields=Map.copyOf(fields); }
    }
    @FunctionalInterface public interface FieldResolver { VerifiedFields resolve(UUID actor,String keyReference)throws Exception; }
    void register(PluginKey mapping,FieldResolver resolver){
        register(mapping.action(),mapping.command(),(actor,reference)->{
            var verified=resolver.resolve(actor,reference);
            return verified==null?null:new Verified(verified.actor(),mapping.arguments(verified.fields()));
        });
    }
    private record Binding(String command, KeyResolver resolver) {}
    private final Map<String, Binding> bindings = new ConcurrentHashMap<>();
    private final Consumer<Runnable> async, main;
    private final Predicate<String> dispatch;
    private volatile boolean closed;
    NativeActions(Consumer<Runnable> async, Consumer<Runnable> main, Predicate<String> dispatch) {
        this.async = async; this.main = main; this.dispatch = dispatch;
    }
    void register(String action, String command, KeyResolver resolver) {
        if (closed) throw new IllegalStateException("Translator closed");
        if (action == null || !action.matches("[a-z][a-z0-9.-]{0,63}")
            || command == null || !command.matches("[a-z][a-z0-9_-]*:[a-z][a-z0-9_-]*")
            || resolver == null) throw new IllegalArgumentException("Use a fixed namespaced native command");
        if (bindings.putIfAbsent(action, new Binding(command, resolver)) != null)
            throw new IllegalArgumentException("Adapter already registered");
    }
    int size() { return bindings.size(); }
    CompletableFuture<Result> execute(UUID actor, String action, String reference) {
        var result = new CompletableFuture<Result>();
        if (closed) return CompletableFuture.completedFuture(Result.UNAVAILABLE);
        Binding binding = action == null ? null : bindings.get(action);
        if (actor == null || binding == null || reference == null || reference.isBlank()
            || reference.length() > 256 || reference.chars().anyMatch(Character::isISOControl))
            return CompletableFuture.completedFuture(Result.REJECTED);
        try { async.accept(() -> {
            if (closed) { result.complete(Result.UNAVAILABLE); return; }
            try {
                Verified verified = binding.resolver.resolve(actor, reference);
                if (verified == null || !actor.equals(verified.actor()) || verified.arguments().isEmpty()
                    || verified.arguments().size() > 64 || verified.arguments().stream().anyMatch(args ->
                        args.size() > 32 || args.stream().anyMatch(arg -> arg.isEmpty() || arg.length() > 256
                            || arg.chars().anyMatch(c -> Character.isWhitespace(c) || Character.isISOControl(c))))) {
                    result.complete(Result.REJECTED); return;
                }
                main.accept(() -> {
                    if (closed) { result.complete(Result.UNAVAILABLE); return; }
                    int completed = 0;
                    try {
                        for (var args : verified.arguments()) {
                            if (!dispatch.test(binding.command + (args.isEmpty() ? "" : " " + String.join(" ", args)))) {
                                result.complete(completed == 0 ? Result.FAILED : Result.PARTIAL); return;
                            }
                            completed++;
                        }
                        result.complete(Result.COMPLETED);
                    } catch (RuntimeException failure) { result.complete(completed == 0 ? Result.FAILED : Result.PARTIAL); }
                });
            } catch (Exception failure) { result.complete(Result.FAILED); }
        }); } catch (RuntimeException failure) { result.complete(Result.UNAVAILABLE); }
        return result;
    }
    @Override public void close() { closed = true; bindings.clear(); }
}
