# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Repository Overview

This directory contains two test projects demonstrating the Purchasely React Native SDK integration. The test projects are separate from the main SDK repository and serve as integration testing and demonstration environments.

**Key Context**: These test projects import `react-native-purchasely` as a dependency. The actual SDK source code lives in the parent directory (`../packages/`). These test projects demonstrate different integration approaches (Expo vs React Native CLI) for the same SDK.

## Project Architecture

### 1. expo-purchasely-test/
Expo-managed workflow test project using development builds (required for native modules).

**Technology Stack**:
- Expo with React Native (versions in `package.json`)
- Requires development builds (cannot use Expo Go due to native modules)
- iOS minimum: 15.1, Android minimum: SDK 24

**Key Configuration**:
- `app.json`: Expo config with build properties plugin for iOS/Android deployment targets
- Uses StoreKit 2 on iOS (`storeKit1: false`)

### 2. rn-purchasely-test/
React Native CLI bare workflow test project.

**Technology Stack**:
- React Native CLI (version in `package.json`)
- iOS requires CocoaPods, Xcode 15+
- Android requires SDK 24+, JDK 17+

**Key Configuration**:
- Standard RN CLI structure with `android/` and `ios/` native directories
- Uses StoreKit 2 on iOS (`storeKit1: false`)

## Common Development Commands

### Expo Project (expo-purchasely-test/)
```bash
cd expo-purchasely-test
npm install

# iOS (requires macOS with Xcode 15+)
npx expo run:ios

# Android
npx expo run:android

# Development server
npm start
```

### React Native CLI Project (rn-purchasely-test/)
```bash
cd rn-purchasely-test
npm install

# iOS setup (macOS only)
cd ios && pod install && cd ..

# iOS development
npm run ios
# Or: open ios/RNPurchaselyTest.xcworkspace

# Android development
npm run android

# Development server
npm start

# Linting
npm run lint

# Testing
npm test
```

## Purchasely SDK Integration Pattern

Both projects use the v6 builder API. Read `App.tsx` in each project for the current calls. `../AGENTS.md` lists the v5 methods that are removed.

## SDK Dependencies

Both projects require these Purchasely packages:
- `react-native-purchasely` - Core SDK
- `@purchasely/react-native-purchasely-google` - Google Play integration
- `@purchasely/react-native-purchasely-android-player` - Android video player

Version alignment is critical - all Purchasely packages should use the same version (see `package.json` in each project).

## Testing Configuration

**Demo API Key**: `fcb39be4-2ba4-4db7-bde3-2a5a1e20745d`
**Test Placement ID**: `ONBOARDING`

When testing with your own Purchasely account:
1. Replace the API key in `App.tsx`
2. Replace placement IDs with your configured placements from the Purchasely console
3. Ensure placements are properly configured with products in the Purchasely dashboard

## Documentation Links
- [Purchasely React Native Docs](https://docs.purchasely.com/docs/installation-react-native)
- [Expo Documentation](https://docs.expo.dev/)
- [React Native Documentation](https://reactnative.dev/)
