import { DeviceEventEmitter } from 'react-native';

import { BridgeEventEmitter } from '../bridgeEventEmitter';

/** Counts like `RCTEventEmitter` on iOS: at zero, the module stops all its events. */
const iosModule = () => {
    let count = 0;
    return {
        addListener: jest.fn(() => {
            count += 1;
        }),
        removeListeners: jest.fn((removed: number) => {
            count = Math.max(count - removed, 0);
        }),
        isObserving: () => count > 0,
    };
};

describe('BridgeEventEmitter', () => {
    it('keeps the other listeners when remove() follows removeAllListeners()', () => {
        const native = iosModule();
        const emitter = new BridgeEventEmitter(native);
        const onEvent = jest.fn();
        emitter.addListener('EVENTS', onEvent);
        const form = emitter.addListener('FORM', jest.fn());

        emitter.removeAllListeners('FORM');
        form.remove();
        form.remove();

        expect(native.isObserving()).toBe(true);
        DeviceEventEmitter.emit('EVENTS', 1);
        expect(onEvent).toHaveBeenCalledTimes(1);
    });

    it('removes every listener of the event, and stops the module after the last one', () => {
        const native = iosModule();
        const emitter = new BridgeEventEmitter(native);
        const first = jest.fn();
        const second = jest.fn();
        emitter.addListener('FORM', first);
        emitter.addListener('FORM', second);

        emitter.removeAllListeners('FORM');
        DeviceEventEmitter.emit('FORM', 1);

        expect(first).not.toHaveBeenCalled();
        expect(second).not.toHaveBeenCalled();
        expect(emitter.listenerCount('FORM')).toBe(0);
        expect(native.isObserving()).toBe(false);
    });
});
