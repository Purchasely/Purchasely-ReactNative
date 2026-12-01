import { useMemo } from 'react';
import { NativeModules } from 'react-native';

import type {
    PLYCustomScreenProps,
    PLYCustomScreenProviderOptions,
    PLYPresentation,
} from './presentationTypes';

/**
 * Runs `call` with the `customScreenId` of the presentation a Custom Screen
 * received. Any other presentation has none: warn and do nothing.
 */
const withCustomScreenId = (
    presentation: PLYPresentation,
    name: string,
    call: (customScreenId: string) => void
): void => {
    const customScreenId = presentation?.customScreenId;
    if (!customScreenId) {
        console.warn(
            `[Purchasely] ${name} ignored: pass the presentation your Custom Screen received in its props`
        );
        return;
    }
    call(customScreenId);
};

/**
 * Registers the React component that renders the Custom Screen steps of
 * Purchasely flows. Register the component with `AppRegistry.registerComponent`
 * first, then call this after `start()`. Replaces any previous provider.
 */
export function setCustomScreenProvider(
    options: PLYCustomScreenProviderOptions
): Promise<void> {
    return NativeModules.Purchasely.setCustomScreenProvider(
        options.componentName
    );
}

/** Removes the Custom Screen provider. */
export function removeCustomScreenProvider(): void {
    NativeModules.Purchasely.removeCustomScreenProvider();
}

/**
 * Runs the connection `connectionId` of the Custom Screen, or its default
 * connection when `connectionId` is omitted.
 */
export function executeConnection(
    presentation: PLYPresentation,
    connectionId?: string
): void {
    withCustomScreenId(presentation, 'executeConnection', (id) =>
        NativeModules.Purchasely.executeConnection(id, connectionId ?? null)
    );
}

/** Goes back to the previous step of the flow that shows the Custom Screen. */
export function customScreenBack(presentation: PLYPresentation): void {
    withCustomScreenId(presentation, 'customScreenBack', (id) =>
        NativeModules.Purchasely.customScreenBack(id)
    );
}

/** Closes the flow that shows the Custom Screen. */
export function customScreenClose(presentation: PLYPresentation): void {
    withCustomScreenId(presentation, 'customScreenClose', (id) =>
        NativeModules.Purchasely.customScreenClose(id)
    );
}

/** Binds the navigation calls to the presentation of the Custom Screen props. */
export function usePurchaselyCustomScreen(props: PLYCustomScreenProps): {
    presentation: PLYPresentation;
    executeConnection: (connectionId?: string) => void;
    back: () => void;
    close: () => void;
} {
    const { presentation } = props;
    return useMemo(
        () => ({
            presentation,
            executeConnection: (connectionId?: string) =>
                executeConnection(presentation, connectionId),
            back: () => customScreenBack(presentation),
            close: () => customScreenClose(presentation),
        }),
        [presentation]
    );
}
