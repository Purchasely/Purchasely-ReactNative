import { NativeModules } from 'react-native'
import {
    customScreenBack,
    customScreenClose,
    executeConnection,
    removeCustomScreenProvider,
    setCustomScreenProvider,
} from '../customScreen'
import type { PLYPresentation } from '../presentationTypes'

jest.mock('react-native', () => ({
    NativeModules: {
        Purchasely: {
            setCustomScreenProvider: jest.fn().mockResolvedValue(null),
            removeCustomScreenProvider: jest.fn(),
            executeConnection: jest.fn(),
            customScreenBack: jest.fn(),
            customScreenClose: jest.fn(),
        },
    },
}))

const native = NativeModules.Purchasely as any

const customScreen = {
    screenId: 'CUSTOM_STEP',
    customScreenId: 'ply_cs_1',
} as PLYPresentation

describe('Custom Screens', () => {
    let warn: jest.SpyInstance

    beforeEach(() => {
        jest.clearAllMocks()
        warn = jest.spyOn(console, 'warn').mockImplementation(() => {})
    })

    afterEach(() => warn.mockRestore())

    it('registers the component name and settles with the native call', async () => {
        await expect(
            setCustomScreenProvider({ componentName: 'MyScreen' })
        ).resolves.toBeNull()
        removeCustomScreenProvider()

        expect(native.setCustomScreenProvider).toHaveBeenCalledWith('MyScreen')
        expect(native.removeCustomScreenProvider).toHaveBeenCalled()
    })

    it('rejects when the native provider is refused', async () => {
        native.setCustomScreenProvider.mockRejectedValueOnce(
            new Error('blank name')
        )
        await expect(
            setCustomScreenProvider({ componentName: ' ' })
        ).rejects.toThrow('blank name')
    })

    it('drives the native step by its customScreenId', () => {
        executeConnection(customScreen)
        executeConnection(customScreen, 'continue')
        customScreenBack(customScreen)
        customScreenClose(customScreen)

        expect(native.executeConnection).toHaveBeenNthCalledWith(1, 'ply_cs_1', null)
        expect(native.executeConnection).toHaveBeenNthCalledWith(2, 'ply_cs_1', 'continue')
        expect(native.customScreenBack).toHaveBeenCalledWith('ply_cs_1')
        expect(native.customScreenClose).toHaveBeenCalledWith('ply_cs_1')
    })

    it('ignores a presentation that is not a Custom Screen', () => {
        const preloaded = { screenId: 'SCREEN' } as PLYPresentation

        executeConnection(preloaded, 'continue')
        customScreenBack(preloaded)
        customScreenClose(preloaded)

        expect(native.executeConnection).not.toHaveBeenCalled()
        expect(native.customScreenBack).not.toHaveBeenCalled()
        expect(native.customScreenClose).not.toHaveBeenCalled()
        expect(warn).toHaveBeenCalledTimes(3)
    })
})
