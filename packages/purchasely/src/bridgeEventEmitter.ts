import { NativeEventEmitter } from 'react-native';
import type { EmitterSubscription } from 'react-native';

/**
 * A `NativeEventEmitter` that takes each listener off the native count once.
 *
 * React Native's `removeAllListeners` settles the native count, but each
 * `remove()` still believes that it owns a listener. A later call takes one more
 * off the count. On iOS, a count of zero calls `stopObserving`, which stops
 * EVERY event of the module, also those of listeners that are still registered.
 *
 * @internal
 */
export class BridgeEventEmitter extends NativeEventEmitter {
    private readonly live = new Map<string, Set<EmitterSubscription>>();

    override addListener(
        eventType: string,
        listener: (event: any) => void,
        context?: object
    ): EmitterSubscription {
        const subscription = super.addListener(eventType, listener, context);
        const remove = subscription.remove.bind(subscription);
        const live = this.live.get(eventType) ?? new Set();
        this.live.set(eventType, live.add(subscription));
        subscription.remove = () => {
            if (live.delete(subscription)) remove();
        };
        return subscription;
    }

    override removeAllListeners(eventType: string): void {
        this.live.get(eventType)?.forEach((subscription) => subscription.remove());
    }
}
