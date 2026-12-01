import React from 'react'
import { Button, SafeAreaView, StyleSheet, Text, View } from 'react-native'
import {
    type PLYCustomScreenProps,
    usePurchaselyCustomScreen,
} from 'react-native-purchasely'

/** Rendered by the SDK for every Custom Screen step of a flow. */
export default function PurchaselyCustomScreen(
    props: PLYCustomScreenProps
): React.JSX.Element {
    const { presentation, executeConnection, back, close } =
        usePurchaselyCustomScreen(props)

    return (
        <SafeAreaView style={styles.screen}>
            <View style={styles.content}>
                <Text style={styles.title}>React Native Custom Screen</Text>
                <Text>Screen: {presentation.screenId}</Text>
                <Text>Flow: {presentation.flowId ?? '-'}</Text>
                {presentation.connections?.map((connection, index) => (
                    <Button
                        key={connection.id ?? index}
                        title={`Connection: ${connection.id}`}
                        onPress={() =>
                            executeConnection(connection.id ?? undefined)
                        }
                    />
                ))}
                <Button title="Default connection" onPress={() => executeConnection()} />
                <Button title="Back" onPress={back} />
                <Button title="Close flow" onPress={close} />
            </View>
        </SafeAreaView>
    )
}

const styles = StyleSheet.create({
    screen: { flex: 1, backgroundColor: '#f7f4ff' },
    content: { flex: 1, justifyContent: 'center', padding: 24, gap: 12 },
    title: { fontSize: 24, fontWeight: '700' },
})
