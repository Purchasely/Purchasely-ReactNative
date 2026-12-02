import React, { useState } from 'react'
import {
    Button,
    SafeAreaView,
    StyleSheet,
    Text,
    TextInput,
    View,
} from 'react-native'
import Purchasely, {
    type PLYCustomScreenProps,
    usePurchaselyCustomScreen,
} from 'react-native-purchasely'

/**
 * Rendered by the SDK for every Custom Screen of the app. One component is
 * registered: it picks the React screen from `presentation.screenId`.
 */
export default function PurchaselyCustomScreen(
    props: PLYCustomScreenProps
): React.JSX.Element {
    switch (props.presentation.screenId) {
        case 'byos_login':
            return <LoginScreen {...props} />
        default:
            return <GenericScreen {...props} />
    }
}

/** Custom Screen `byos_login`: logs the user in, then runs the default connection. */
function LoginScreen(props: PLYCustomScreenProps): React.JSX.Element {
    const { executeConnection, close } = usePurchaselyCustomScreen(props)
    const [userId, setUserId] = useState('')

    const login = async () => {
        await Purchasely.userLogin(userId.trim())
        executeConnection()
    }

    return (
        <SafeAreaView style={styles.screen}>
            <View style={styles.content}>
                <Text style={styles.title}>Log in</Text>
                <TextInput
                    style={styles.input}
                    placeholder="User ID"
                    autoCapitalize="none"
                    value={userId}
                    onChangeText={setUserId}
                />
                <Button
                    title="Log in and continue"
                    disabled={userId.trim() === ''}
                    onPress={login}
                />
                <Button title="Close flow" onPress={close} />
            </View>
        </SafeAreaView>
    )
}

/** Any other Custom Screen: shows the presentation and its connections. */
function GenericScreen(props: PLYCustomScreenProps): React.JSX.Element {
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
    input: {
        borderWidth: 1,
        borderColor: '#c9c2e0',
        borderRadius: 8,
        padding: 12,
        backgroundColor: '#fff',
    },
})
