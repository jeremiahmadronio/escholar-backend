package egov.scholarship.escholar.auth.service.mfa;

import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Factory that resolves the {@link MfaProvider} strategy for a given {@link MfaChannel}.
 */
@Component
public class MfaProviderFactory {

    private final Map<MfaChannel, MfaProvider> providers;

    public MfaProviderFactory(List<MfaProvider> providerList) {
        Map<MfaChannel, MfaProvider> map = new EnumMap<>(MfaChannel.class);
        for (MfaProvider provider : providerList) {
            map.put(provider.getChannel(), provider);
        }
        this.providers = Map.copyOf(map);
    }

    /** Returns the MFA provider registered for the requested channel. */
    public MfaProvider getProvider(MfaChannel channel) {
        MfaProvider provider = providers.get(channel);
        if (provider == null) {
            throw new IllegalArgumentException("Unsupported MFA channel: " + channel);
        }
        return provider;
    }

    /** Returns the default email MFA provider. */
    public MfaProvider getDefaultProvider() {
        return getProvider(MfaChannel.EMAIL);
    }
}
