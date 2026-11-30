import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.web3j.codegen.SolidityFunctionWrapperGenerator;

public class GenerateWrapperTest {

    @Test
    @EnabledIfSystemProperty(named = "wrapper.contract", matches = ".+")
    void generateWrapper() {
        String contrato = System.getProperty("wrapper.contract");

        String[] args = {
                "-a", "target/contracts/" + contrato + ".abi",
                "-b", "target/contracts/" + contrato + ".bin",
                "-o", "src/main/java",
                "-p", "me.gimenez.server.blockchain.contracts"
        };

        SolidityFunctionWrapperGenerator.main(args);
    }
}
