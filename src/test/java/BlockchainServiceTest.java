
import me.gimenez.server.blockchain.BlockchainService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigInteger;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
public class BlockchainServiceTest {

    @InjectMocks
    private BlockchainService blockchainService;

    @Test
    void shouldRetrieveCurrentBlockNumber() throws Exception {
        BigInteger blockNumber = blockchainService.getBlockNumber();

        System.out.println("Current block: " + blockNumber);

        assertThat(blockNumber).isGreaterThan(BigInteger.ZERO);
    }



}
