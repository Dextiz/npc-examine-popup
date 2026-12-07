package se.sandr.npcexamine;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

public final class NpcExamineDev
{
    public static void main(String[] args) throws Exception
    {
        if (System.getProperty("npc.reload.jar") == null)
        {
            ExternalPluginManager.loadBuiltin(NpcExaminePlugin.class);
        }
        else
        {
            ExternalPluginManager.loadBuiltin(DevReloadPlugin.class);
        }
        RuneLite.main(args);
    }
}
